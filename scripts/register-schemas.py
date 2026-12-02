import json
import time
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

BASE = "http://schema-registry:8081"


def call(path, payload, method):
    request = Request(BASE + path, data=json.dumps(payload).encode(),
                      headers={"Content-Type": "application/vnd.schemaregistry.v1+json"},
                      method=method)
    for attempt in range(8):
        try:
            with urlopen(request, timeout=10) as result:
                return json.load(result)
        except (HTTPError, URLError, TimeoutError) as error:
            if (isinstance(error, HTTPError) and error.code < 500) or attempt == 7:
                raise
            print(f"Registry retry {method} {path}: {error}", flush=True)
            time.sleep(2)


for topic, schema in (("orders.created", "OrderCreatedEvent"),
                      ("reservations.completed", "ReservationCompletedEvent")):
    subject = topic + "-value"
    policy = call(f"/config/{subject}", {"compatibility": "BACKWARD"}, "PUT")
    result = call(f"/subjects/{subject}/versions",
                  {"schema": Path(f"/schema/{schema}.avsc").read_text(), "schemaType": "AVRO"}, "POST")
    print(subject, policy, result)
