"""Integration check for an empty, disposable PostgreSQL database."""
import importlib
import json

import os
from pathlib import Path
from struct import unpack
from uuid import uuid4

from confluent_kafka.schema_registry import Schema
from confluent_kafka.schema_registry.avro import AvroDeserializer, AvroSerializer
from confluent_kafka.serialization import MessageField, SerializationContext
from fastapi.testclient import TestClient

import service
from storage import connect, setup


class RegistryStub:
    """Only replaces Schema Registry's REST transport, not the Avro codec."""

    def __init__(self, schema_id, source):
        self.schema_id = schema_id
        self.schema = Schema(source, "AVRO")

    def lookup_schema(self, subject, schema, normalize=False):
        assert subject.endswith("-value") and json.loads(schema.schema_str) == json.loads(self.schema.schema_str)
        return type("Registered", (), {"schema_id": self.schema_id})()

    def get_schema(self, schema_id):
        assert schema_id == self.schema_id
        return self.schema


def roundtrip(name, topic, schema_id, event):
    schema = Path(f"docs/schema/{name}.avsc").read_text()
    registry = RegistryStub(schema_id, schema)
    context = SerializationContext(topic, MessageField.VALUE)
    wire = AvroSerializer(registry, schema, conf={"auto.register.schemas": False})(event, context)
    assert unpack(">bI", wire[:5]) == (0, schema_id)
    return AvroDeserializer(registry)(wire, context)


def run():
    setup("orders")
    setup("payments")
    account_id = str(uuid4())
    user_id = str(uuid4())
    with connect() as db:
        db.execute("INSERT INTO accounts (id,user_id,fiat,crypto) VALUES (%s,%s,100,1)",
                   (account_id, user_id))
    orders = TestClient(service.app)
    data = {"accountId": account_id, "symbol": "BTC/USD", "side": "BUY",
            "type": "LIMIT", "quantity": 0.1, "price": 25}
    key = str(uuid4())
    headers = {"Idempotency-Key": key}
    for invalid in ({"quantity": "0.1"}, {"extra": True}, {"accountId": "1-1-1-1-1"}, {"side": 0}, {"type": "MARKET"}):
        response = orders.post("/api/orders", json={**data, **invalid})
        assert response.status_code == 400, response.text
        assert response.headers["content-type"] == "application/problem+json"
    created = orders.post("/api/orders", json=data, headers=headers)
    assert created.status_code == 202, created.text
    original = created.json()
    location = created.headers["Location"]
    assert original["status"] == "PENDING" and original["createdAt"]
    assert orders.post("/api/orders", json=data, headers=headers).json()["id"] == original["id"]
    assert orders.post("/api/orders", json={**data, "price": 24}, headers=headers).status_code == 409
    print("PASS validation, 202/Location and idempotent POST")
    with connect() as db:
        rows = db.execute("SELECT payload FROM outbox WHERE queue=%s AND event_id=%s",
                          (service.CREATED, original["id"])).fetchall()
    assert len(rows) == 1
    event = roundtrip("OrderCreatedEvent", service.CREATED, 7, rows[0]["payload"])
    assert event["amount"] == "2.5"
    os.environ["SERVICE_ROLE"] = "payments"
    payments = importlib.reload(service)
    payments.handle_order(event)
    payments.handle_order(event)
    with connect() as db:
        rows = db.execute("SELECT payload FROM outbox WHERE queue=%s AND event_id=%s",
                          (payments.COMPLETED, original["id"])).fetchall()
        assert len(rows) == 1
        account = db.execute("SELECT fiat,held_fiat FROM accounts WHERE id=%s", (account_id,)).fetchone()
        assert str(account["fiat"]) == "97.5" and str(account["held_fiat"]) == "2.5", account
    view = TestClient(payments.app).get("/api/accounts/" + account_id).json()
    assert view["status"] == "ACTIVE" and view["heldFiat"] == 2.5
    completed = roundtrip("ReservationCompletedEvent", payments.COMPLETED, 8, rows[0]["payload"])
    payments.finish_order(completed)
    payments.finish_order(completed)
    assert orders.get(location).json()["status"] == "ACCEPTED"
    print("PASS binary Avro roundtrip and schema ID for both events")
    print("PASS PostgreSQL: duplicate delivery held 2.5 USD once and created one response")
    print("PASS order status changed to ACCEPTED; duplicate result did not change it")


if __name__ == "__main__":
    run()
