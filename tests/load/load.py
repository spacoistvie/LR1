import argparse
import json
import time
from urllib.request import Request, urlopen
from uuid import uuid4

parser = argparse.ArgumentParser()
parser.add_argument("--seconds", type=float, default=30)
parser.add_argument("--account", default="550e8400-e29b-41d4-a716-446655440000")
args = parser.parse_args()
ends = time.monotonic() + args.seconds
body = json.dumps({"accountId": args.account, "symbol": "BTC/USD", "side": "BUY",
                   "type": "LIMIT", "quantity": 0.01, "price": 100}).encode()
while time.monotonic() < ends:
    request = Request("http://127.0.0.1:8080/api/orders", data=body,
                      headers={"Content-Type": "application/json", "Idempotency-Key": str(uuid4())})
    with urlopen(request, timeout=5) as response:
        if response.status != 202:
            raise RuntimeError(f"Expected 202, received {response.status}")
        print(json.load(response)["id"], flush=True)
    time.sleep(0.35)
