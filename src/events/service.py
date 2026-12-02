import logging
import os
import time
from decimal import Decimal
from threading import Thread
from typing import Annotated, Literal
import re
from uuid import UUID, uuid4

import uvicorn
from fastapi import FastAPI, Header, Request, Response
from fastapi.exceptions import RequestValidationError
from fastapi.responses import HTMLResponse, JSONResponse
from pydantic import BaseModel, BeforeValidator, ConfigDict, Field, model_validator
from psycopg import OperationalError
from psycopg.types.json import Jsonb
from starlette.exceptions import HTTPException

from events import COMPLETED, CREATED, consume, enqueue, relay
from storage import connect, setup

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
LOG = logging.getLogger("tradingcore")
ROLE = os.getenv("SERVICE_ROLE", "orders")
SYMBOL = os.getenv("TRADING_SYMBOL", "BTC/USD")
MARKET_PRICE = Decimal(os.getenv("TRADING_MARKET_PRICE", "50000"))
app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
def must_be_number(value):
    if type(value) not in (int, float):
        raise ValueError("Expected a JSON number")
    return value


def canonical_uuid(value):
    if not isinstance(value, str) or not re.fullmatch(
            r"[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}", value):
        raise ValueError("Expected UUID in 8-4-4-4-12 form")
    return value


CanonicalUUID = Annotated[UUID, BeforeValidator(canonical_uuid)]
Amount = Annotated[Decimal, Field(ge=0, max_digits=18, decimal_places=8), BeforeValidator(must_be_number)]
Positive = Annotated[Decimal, Field(gt=0, max_digits=18, decimal_places=8), BeforeValidator(must_be_number)]


class Input(BaseModel):
    model_config = ConfigDict(extra="forbid")


class Order(Input):
    accountId: CanonicalUUID
    symbol: str
    side: Literal["BUY", "SELL"]
    type: Literal["LIMIT", "MARKET"]
    quantity: Positive
    price: Positive | None = None

    @model_validator(mode="after")
    def check_price(self):
        if self.symbol != SYMBOL:
            raise ValueError(f"Only {SYMBOL} is supported")
        if self.type == "LIMIT" and self.price is None:
            raise ValueError("LIMIT requires a positive price")
        if self.type == "MARKET" and "price" in self.model_fields_set:
            raise ValueError("MARKET does not accept a price")
        return self


class Account(Input):
    userId: CanonicalUUID
    initialFiat: Amount = Decimal(0)
    initialCrypto: Amount = Decimal(0)


class Hold(Input):
    orderId: CanonicalUUID
    amount: Positive
    currency: Literal["USD", "BTC"]


def problem(request, status, detail, headers=None):
    return JSONResponse({
        "type": f"https://tradingcore.io/errors/http-{status}",
        "title": {400: "Bad Request", 404: "Not Found", 405: "Method Not Allowed",
                  409: "Conflict", 415: "Unsupported Media Type", 503: "Service Unavailable"}.get(status, "Request Error"),
        "status": status, "detail": detail, "instance": request.url.path,
    }, status_code=status, media_type="application/problem+json", headers=headers)


@app.exception_handler(HTTPException)
async def http_problem(request, error):
    return problem(request, error.status_code, str(error.detail), error.headers)


@app.exception_handler(RequestValidationError)
async def invalid_input(request, error):
    return problem(request, 400, "; ".join(f"{e['loc'][-1]}: {e['msg']}" for e in error.errors()))


@app.exception_handler(OperationalError)
async def unavailable(request, error):
    LOG.warning("PostgreSQL unavailable: %s", error)
    return problem(request, 503, "Storage temporarily unavailable")


@app.middleware("http")
async def content_type(request: Request, call_next):
    if request.method == "POST" and request.url.path.startswith("/api/"):
        if request.headers.get("content-type", "").split(";")[0].strip().lower() != "application/json":
            return problem(request, 415, "Expected application/json")
    return await call_next(request)


@app.get("/health")
def health():
    with connect() as db:
        db.execute("SELECT 1")
    return {"status": "UP"}


def order_view(row):
    payload = dict(row["payload"])
    for field in ("quantity", "price"):
        if payload[field] is not None:
            payload[field] = float(payload[field])
    return {"id": row["id"], "status": row["status"], "reason": row["reason"],
            "createdAt": row["created_at"], **payload}


def finish_order(event):
    with connect() as db:
        db.execute("""
            UPDATE orders SET status=%s,reason=NULLIF(%s,'')
            WHERE id=%s AND account_id=%s AND status='PENDING'
        """, (event["status"], event["reason"], event["orderId"], event["accountId"]))


def reserve(db, order_id, account_id, amount, currency):
    inserted = db.execute("""
        INSERT INTO reservations (order_id,account_id,amount,currency,status,reason)
        VALUES (%s,%s,%s,%s,'REJECTED','') ON CONFLICT DO NOTHING RETURNING order_id
    """, (order_id, account_id, amount, currency)).fetchone()
    if not inserted:
        row = db.execute("SELECT * FROM reservations WHERE order_id=%s", (order_id,)).fetchone()
        if (str(row["account_id"]), row["amount"], row["currency"]) != (str(account_id), amount, currency):
            raise HTTPException(409, "Order ID already used for a different reservation")
        LOG.info("Replay skipped duplicate orderId=%s", order_id)
        return row["status"], row["reason"], False
    if currency == "USD":
        statement = "UPDATE accounts SET fiat=fiat-%s, held_fiat=held_fiat+%s WHERE id=%s AND fiat >= %s"
    elif currency == "BTC":
        statement = "UPDATE accounts SET crypto=crypto-%s, held_crypto=held_crypto+%s WHERE id=%s AND crypto >= %s"
    else:
        raise ValueError(f"Unsupported currency: {currency}")
    updated = db.execute(statement, (amount, amount, account_id, amount)).rowcount
    exists = updated or db.execute("SELECT 1 FROM accounts WHERE id=%s", (account_id,)).fetchone()
    status = "ACCEPTED" if updated else "REJECTED"
    reason = "" if updated else ("INSUFFICIENT_FUNDS" if exists else "ACCOUNT_NOT_FOUND")
    db.execute("UPDATE reservations SET status=%s,reason=%s WHERE order_id=%s", (status, reason, order_id))
    return status, reason, True


def handle_order(event):
    with connect() as db:
        status, reason, created = reserve(db, event["orderId"], event["accountId"],
                                          Decimal(event["amount"]), event["currency"])
        if created:
            enqueue(db, COMPLETED, event["orderId"], {
                "orderId": event["orderId"], "accountId": event["accountId"],
                "status": status, "reason": reason,
            })
    if created:
        LOG.info("Avro event processed orderId=%s status=%s", event["orderId"], status)


if ROLE == "orders":
    @app.post("/api/orders", status_code=202)
    def create_order(order: Order, response: Response,
                     idempotency_key: Annotated[str | None, Header(pattern=r"^[A-Za-z0-9._-]{1,128}$")] = None):
        payload = order.model_dump(mode="json")
        payload["quantity"] = format(order.quantity.normalize(), "f")
        payload["price"] = format(order.price.normalize(), "f") if order.price is not None else None
        order_id = uuid4()
        with connect() as db:
            row = db.execute("""
                INSERT INTO orders (id,account_id,request_key,payload)
                VALUES (%s,%s,%s,%s) ON CONFLICT (account_id,request_key) DO NOTHING RETURNING *
            """, (order_id, order.accountId, idempotency_key, Jsonb(payload))).fetchone()
            if row:
                amount = order.quantity if order.side == "SELL" else order.quantity * (order.price or MARKET_PRICE)
                enqueue(db, CREATED, order_id, {
                    "orderId": str(order_id), "accountId": str(order.accountId), "amount": str(amount),
                    "currency": "BTC" if order.side == "SELL" else "USD",
                    "timestamp": time.time_ns() // 1_000_000,
                })
            else:
                row = db.execute("SELECT * FROM orders WHERE account_id=%s AND request_key=%s",
                                 (order.accountId, idempotency_key)).fetchone()
                if row["payload"] != payload:
                    raise HTTPException(409, "Idempotency key already used with a different order")
        response.headers["Location"] = f"/api/orders/{row['id']}"
        return order_view(row)

    @app.get("/api/orders")
    def list_orders(accountId: CanonicalUUID):
        with connect() as db:
            return [order_view(row) for row in db.execute(
                "SELECT * FROM orders WHERE account_id=%s ORDER BY id", (accountId,))]

    @app.get("/api/orders/{order_id}")
    def get_order(order_id: CanonicalUUID):
        with connect() as db:
            row = db.execute("SELECT * FROM orders WHERE id=%s", (order_id,)).fetchone()
        if not row:
            raise HTTPException(404, "Order not found")
        return order_view(row)
else:
    def account_view(row):
        return {"id": row["id"], "userId": row["user_id"], "status": "ACTIVE", "fiatBalance": float(row["fiat"]),
                "cryptoBalance": float(row["crypto"]), "heldFiat": float(row["held_fiat"]),
                "heldCrypto": float(row["held_crypto"])}

    @app.post("/api/accounts", status_code=201)
    def create_account(account: Account):
        with connect() as db:
            row = db.execute("INSERT INTO accounts (id,user_id,fiat,crypto) VALUES (%s,%s,%s,%s) RETURNING *",
                             (uuid4(), account.userId, account.initialFiat, account.initialCrypto)).fetchone()
        return account_view(row)

    @app.get("/api/accounts/{account_id}")
    def get_account(account_id: CanonicalUUID):
        with connect() as db:
            row = db.execute("SELECT * FROM accounts WHERE id=%s", (account_id,)).fetchone()
        if not row:
            raise HTTPException(404, "Account not found")
        return account_view(row)

    @app.post("/api/accounts/{account_id}/hold")
    def hold_account(account_id: CanonicalUUID, hold: Hold):
        with connect() as db:
            status, reason, _ = reserve(db, hold.orderId, account_id, hold.amount, hold.currency)
            row = db.execute("SELECT * FROM accounts WHERE id=%s", (account_id,)).fetchone()
        if status != "ACCEPTED":
            raise HTTPException(404 if reason == "ACCOUNT_NOT_FOUND" else 400, reason)
        remaining = row["fiat"] if hold.currency == "USD" else row["crypto"]
        return {"accountId": account_id, "orderId": hold.orderId, "heldAmount": float(hold.amount),
                "currency": hold.currency, "remainingBalance": float(remaining)}

    @app.get("/docs", response_class=HTMLResponse)
    def docs():
        return """<!doctype html><meta charset="utf-8"><title>TradingCore</title>
<link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/swagger-ui-dist@5.21.0/swagger-ui.css">
<div id="swagger-ui"></div>
<script src="https://cdn.jsdelivr.net/npm/swagger-ui-dist@5.21.0/swagger-ui-bundle.js"></script>
<script>SwaggerUIBundle({url:'/openapi.yaml',dom_id:'#swagger-ui'});</script>"""


def supervise(topic, group, handler):
    while True:
        try:
            consume(topic, group, handler)
        except Exception as error:
            LOG.warning("consumer reconnect: %s", error)
            time.sleep(2)


if __name__ == "__main__":
    setup(ROLE)
    if ROLE == "orders":
        target, topic, group, handler = CREATED, COMPLETED, "order-results", finish_order
    else:
        target, topic, group, handler = COMPLETED, CREATED, "payment-group", handle_order
    Thread(target=relay, args=(target,), daemon=True).start()
    Thread(target=supervise, args=(topic, group, handler), daemon=True).start()
    uvicorn.run(app, host="0.0.0.0", port=8080)
