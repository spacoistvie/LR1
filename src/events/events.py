import logging
import os
import time
from pathlib import Path

from confluent_kafka import Consumer, KafkaException, Producer
from confluent_kafka.schema_registry import SchemaRegistryClient
from confluent_kafka.schema_registry.avro import AvroDeserializer, AvroSerializer
from confluent_kafka.serialization import MessageField, SerializationContext
from psycopg.types.json import Jsonb

from storage import connect

LOG = logging.getLogger(__name__)
CREATED = "orders.created"
COMPLETED = "reservations.completed"
SCHEMAS = {CREATED: "OrderCreatedEvent", COMPLETED: "ReservationCompletedEvent"}
BROKERS = os.environ.get("KAFKA_BOOTSTRAP_SERVERS", "kafka-1:9091,kafka-2:9092,kafka-3:9093")


def registry():
    return SchemaRegistryClient({"url": os.environ["SCHEMA_REGISTRY_URL"], "timeout": 5})


def relay(topic):
    schema = Path(f"schema/{SCHEMAS[topic]}.avsc").read_text()
    serializer = AvroSerializer(registry(), schema, conf={"auto.register.schemas": False})
    producer = Producer({
        "bootstrap.servers": BROKERS,
        "acks": "all",
        "enable.idempotence": True,
        "delivery.timeout.ms": 12000,
        "request.timeout.ms": 4000,
    })
    while True:
        try:
            with connect() as db:
                row = db.execute("""
                    SELECT event_id,payload FROM outbox WHERE queue=%s
                    ORDER BY created_at LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (topic,)).fetchone()
                if row:
                    delivered = []
                    producer.produce(
                        topic, key=str(row["event_id"]),
                        value=serializer(row["payload"], SerializationContext(topic, MessageField.VALUE)),
                        on_delivery=lambda error, message: delivered.append((error, message)),
                    )
                    if producer.flush(15) or not delivered or delivered[0][0]:
                        raise RuntimeError(f"delivery unconfirmed for {row['event_id']}")
                    _, message = delivered[0]
                    db.execute("DELETE FROM outbox WHERE queue=%s AND event_id=%s", (topic, row["event_id"]))
                    LOG.info("published %s id=%s partition=%s offset=%s",
                             topic, row["event_id"], message.partition(), message.offset())
            if not row:
                time.sleep(0.1)
        except Exception as error:
            LOG.warning("outbox retry: %s", error)
            time.sleep(1)


def consume(topic, group, handler):
    reader = AvroDeserializer(registry())
    consumer = Consumer({
        "bootstrap.servers": BROKERS, "group.id": group,
        "auto.offset.reset": "earliest", "enable.auto.commit": False,
        "enable.auto.offset.store": False,
    })
    consumer.subscribe([topic])
    try:
        while True:
            message = consumer.poll(1)
            if message is None:
                continue
            if message.error():
                if message.error().fatal():
                    raise KafkaException(message.error())
                LOG.warning("poll: %s", message.error())
                continue
            try:
                event = reader(message.value(), SerializationContext(topic, MessageField.VALUE))
                handler(event)
                consumer.commit(message=message, asynchronous=False)
            except Exception:
                LOG.exception("cannot commit %s/%s; retrying same offset", topic, message.offset())
                time.sleep(1)
                # Rejoin instead of advancing past an uncommitted record.
                raise
    finally:
        consumer.close()


def enqueue(db, topic, order_id, payload):
    db.execute("INSERT INTO outbox (queue,event_id,payload) VALUES (%s,%s,%s)",
               (topic, order_id, Jsonb(payload)))
