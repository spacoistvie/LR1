import os
import psycopg
from psycopg.rows import dict_row

ORDERS_DDL = """
CREATE TABLE IF NOT EXISTS orders (
 id uuid PRIMARY KEY, account_id uuid NOT NULL, request_key text,
 payload jsonb NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
 status text NOT NULL DEFAULT 'PENDING', reason text,
 UNIQUE(account_id, request_key)
);
"""

PAYMENTS_DDL = """
CREATE TABLE IF NOT EXISTS accounts (
 id uuid PRIMARY KEY, user_id uuid NOT NULL, fiat numeric NOT NULL, crypto numeric NOT NULL,
 held_fiat numeric NOT NULL DEFAULT 0, held_crypto numeric NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS reservations (
 order_id uuid PRIMARY KEY, account_id uuid NOT NULL,
 amount numeric NOT NULL, currency text NOT NULL, status text NOT NULL, reason text NOT NULL
);
"""

OUTBOX_DDL = """
CREATE TABLE IF NOT EXISTS outbox (
 queue text NOT NULL, event_id uuid NOT NULL, payload jsonb NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now(),
 PRIMARY KEY(queue, event_id)
);
"""


def connect():
    return psycopg.connect(os.environ["DATABASE_URL"], connect_timeout=3,
                           options="-c statement_timeout=2000 -c lock_timeout=1500",
                           row_factory=dict_row)


def setup(role):
    with connect() as db:
        db.execute("SELECT pg_advisory_xact_lock(319301)")
        db.execute(ORDERS_DDL if role == "orders" else PAYMENTS_DDL)
        db.execute(OUTBOX_DDL)
        if role == "payments" and os.getenv("DEMO_ACCOUNT", "true") == "true":
            db.execute("""
                INSERT INTO accounts (id,user_id,fiat,crypto)
                VALUES ('550e8400-e29b-41d4-a716-446655440000',
                        'aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee',1000000,100)
                ON CONFLICT DO NOTHING
            """)
