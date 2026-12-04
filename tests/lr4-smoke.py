import json
import os
from time import monotonic, sleep
from urllib.request import Request, urlopen
from uuid import uuid4


def call(path, payload=None, expected=200):
    request = Request(os.environ["BASE_URL"] + path,
                      data=json.dumps(payload).encode() if payload is not None else None,
                      headers={"Host": os.environ["INGRESS_HOST"], "Content-Type": "application/json"})
    with urlopen(request, timeout=8) as response:
        assert response.status == expected, response.status
        return json.load(response)


account = call("/api/accounts", {"userId": str(uuid4()), "initialFiat": 100}, 201)
order = call("/api/orders", {
    "accountId": account["id"], "symbol": "BTC/USD", "side": "BUY", "type": "LIMIT",
    "quantity": 0.01, "price": 100,
}, 202)
deadline = monotonic() + 60
while monotonic() < deadline:
    order = call("/api/orders/" + order["id"])
    if order["status"] != "PENDING":
        break
    sleep(0.5)
assert order["status"] == "ACCEPTED", order
after = call("/api/accounts/" + account["id"])
assert after["heldFiat"] == 1, after
print(f"Kafka/Avro: {order['id']} ACCEPTED, heldFiat={after['heldFiat']}")
