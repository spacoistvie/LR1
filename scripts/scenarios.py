import json
import re
import subprocess
import sys
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

GATEWAY = "http://127.0.0.1:8080"


def compose(*args):
    return subprocess.check_output(["docker", "compose", *args], text=True, timeout=150)


def request(path, data=None, expected=200, key=None):
    headers = {"Content-Type": "application/json"}
    if key:
        headers["Idempotency-Key"] = key
    time.sleep(0.24)
    try:
        response = urlopen(Request(GATEWAY + path, data=json.dumps(data).encode() if data else None,
                                   headers=headers), timeout=5)
    except HTTPError as error:
        response = error
    with response:
        body = json.load(response)
        assert response.status == expected, (response.status, body)
        return body


def account():
    return request("/api/accounts", {"userId": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
                    "initialFiat": 500}, expected=201)["id"]


def order(account_id):
    return {"accountId": account_id, "symbol": "BTC/USD", "side": "BUY",
            "type": "LIMIT", "quantity": 0.01, "price": 100}


def state(order_id, expected="ACCEPTED"):
    end = time.monotonic() + 40
    while time.monotonic() < end:
        result = request("/api/orders/" + order_id)
        if result["status"] != "PENDING":
            assert result["status"] == expected, result
            return result
        time.sleep(0.4)
    raise RuntimeError(f"Order {order_id} did not reach {expected}")


def smoke():
    account_id = account()
    data = order(account_id)
    request("/api/orders", {**data, "extra": True}, expected=400)
    request("/api/orders", {**data, "type": "MARKET"}, expected=400)
    first = request("/api/orders", data, expected=202, key="smoke")
    second = request("/api/orders", data, expected=202, key="smoke")
    assert first["id"] == second["id"]
    request("/api/orders", {**data, "price": 200}, expected=409, key="smoke")
    state(first["id"])
    rejected = request("/api/orders", {**data, "price": 100000}, expected=202)
    state(rejected["id"], "REJECTED")
    assert request("/api/accounts/" + account_id)["heldFiat"] == 1
    print("API: validation, idempotency, accepted/rejected and balance: OK")


def topic(broker):
    info = compose("exec", "-T", f"kafka-{broker}", "kafka-topics", "--bootstrap-server",
                   f"localhost:909{broker}", "--describe", "--topic", "orders.created")
    print(info, flush=True)
    rows = {int(p): (int(leader), set(map(int, isr.split(","))))
            for p, leader, isr in re.findall(r"Partition:\s*(\d+)\s+Leader:\s*(-?\d+).*?Isr:\s*([\d,]+)", info, re.I)}
    assert len(rows) == 3, info
    return rows


def chaos():
    account_id = account()
    before = topic(1)
    assert all(replicas == {1, 2, 3} for _, replicas in before.values()), before
    if all(leader != 2 for leader, _ in before.values()):
        # Repeated runs can start before Kafka moves leadership back to preferred replicas.
        for assigned_partition in before:
            print(compose("exec", "-T", "kafka-1", "kafka-leader-election",
                          "--bootstrap-server", "localhost:9091", "--election-type", "preferred",
                          "--topic", "orders.created", "--partition", str(assigned_partition)), flush=True)
        before = topic(1)
    partition = next(p for p, (leader, _) in before.items() if leader == 2)
    leader = 2
    survivor = next(i for i in (1, 2, 3) if i != leader)
    with subprocess.Popen([sys.executable, "tests/load/load.py", "--seconds", "55",
                           "--account", account_id], stdout=subprocess.PIPE, text=True) as load:
        cutoff = time.time()
        try:
            assert load.stdout
            first = load.stdout.readline().strip()
            assert first, "Load did not start"
            time.sleep(3)
            print(f"Stopping leader kafka-{leader} of partition {partition}", flush=True)
            print(compose("stop", "--timeout", "0", f"kafka-{leader}"), flush=True)
            ids_pipe, _ = load.communicate(timeout=80)
            assert load.returncode == 0
            ids = [first, *ids_pipe.splitlines()]
            assert len(ids) >= 10, ids
            after = topic(survivor)
            assert after[partition][0] != leader and len(after[partition][1]) == 2, after
            for order_id in ids:
                state(order_id)
            logs = compose("logs", "--since", str(int(cutoff)), "order-service", "payment-service")
            assert "published orders.created" in logs and "Avro event processed" in logs, logs
            print(f"Checked {len(ids)} orders")
        finally:
            print(compose("start", f"kafka-{leader}"), flush=True)


def replay():
    account_id = account()
    result = request("/api/orders", order(account_id), expected=202)
    state(result["id"])
    before = request("/api/accounts/" + account_id)
    cutoff = str(int(time.time()))
    compose("stop", "payment-service")
    try:
        # A terminated process can remain in Kafka's group until its session expires.
        deadline = time.monotonic() + 85
        while True:
            offsets = compose("exec", "-T", "kafka-1", "kafka-consumer-groups",
                             "--bootstrap-server", "localhost:9091", "--group", "payment-group",
                             "--topic", "orders.created", "--reset-offsets", "--to-earliest", "--execute")
            if "NEW-OFFSET" in offsets and "orders.created" in offsets:
                rows = re.findall(r"^payment-group\s+orders\.created\s+(\d+)\s+(\d+)\s*$",
                                  offsets, re.M)
                assert len(rows) == 3, offsets
                print(offsets, flush=True)
                break
            if time.monotonic() > deadline:
                raise RuntimeError(f"Offsets were not reset: {offsets}")
            time.sleep(2)
    finally:
        compose("up", "--detach", "--no-deps", "--no-build", "payment-service")
    deadline = time.monotonic() + 90
    expected = f"Replay skipped duplicate orderId={result['id']}"
    while time.monotonic() < deadline:
        logs = compose("logs", "--since", cutoff, "payment-service")
        if expected in logs:
            print(logs)
            break
        time.sleep(1)
    else:
        raise RuntimeError("The test order was not replayed")
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        progress = compose("exec", "-T", "kafka-1", "kafka-consumer-groups",
                           "--bootstrap-server", "localhost:9091", "--group", "payment-group", "--describe")
        lags = re.findall(r"^payment-group\s+orders\.created\s+\d+\s+\d+\s+\d+\s+(\d+)",
                          progress, re.M)
        if lags == ["0", "0", "0"]:
            print(progress)
            break
        time.sleep(2)
    else:
        raise RuntimeError("The group did not catch up on all three partitions")
    after = request("/api/accounts/" + account_id)
    assert before == after, (before, after)
    print(f"Replay: heldFiat before={before['heldFiat']} after={after['heldFiat']}")


if __name__ == "__main__":
    {"smoke": smoke, "chaos": chaos, "replay": replay}[sys.argv[1]]()
