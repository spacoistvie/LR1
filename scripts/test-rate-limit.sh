#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

python3 - <<'PY'
import json
import os
import shlex
import subprocess
import time
from urllib.error import HTTPError
from urllib.parse import urlsplit
from urllib.request import ProxyHandler, build_opener

account = "550e8400-e29b-41d4-a716-446655440000"
gateway = "http://127.0.0.1:8080"
accounts = f"/api/accounts/{account}"
orders = f"/api/orders?accountId={account}"
opener = build_opener(ProxyHandler({}))
compose = shlex.split(os.environ.get("COMPOSE", "docker compose"))
clock_command = os.environ.get("REDIS_TIME_COMMAND")
redis_clock = (
    shlex.split(clock_command) if clock_command else
    [*compose, "exec", "-T", "redis", "redis-cli", "--raw", "TIME"]
)


def redis_time():
    result = subprocess.check_output(redis_clock, text=True, timeout=5)
    seconds, microseconds = map(int, result.split())
    return seconds, microseconds


def get(path):
    try:
        response = opener.open(gateway + path, timeout=3)
    except HTTPError as error:
        response = error
    with response:
        return response.status, response.headers, response.read()


def require(condition, message):
    if not condition:
        raise SystemExit(message)


print("TradingCore | Общая корзина Token Bucket для одного IP", flush=True)
for attempt in range(1, 7):
    # Не тратим токены в течение полной секунды перед попыткой.
    time.sleep(1.1)
    start, fraction = redis_time()
    if fraction > 400_000:
        time.sleep((1_000_000 - fraction) / 1_000_000 + 0.02)
        start, fraction = redis_time()

    # Исчерпываем корзину на счётах, затем проверяем оба маршрута.
    paths = [accounts] * 6 + [orders]
    results = [get(path) for path in paths]
    end, end_fraction = redis_time()
    if end == start:
        break
    print(f"Попытка {attempt}: запросы пересекли границу секунды Redis, повторяем.", flush=True)
else:
    raise SystemExit("Не удалось выполнить все запросы до пополнения корзины за 6 попыток.")

print(f"Замеры Redis TIME: {start}.{fraction:06d} — {end}.{end_fraction:06d}.")
for index, (path, (status, headers, body)) in enumerate(zip(paths, results), start=1):
    label = "/api/accounts" if path == accounts else "/api/orders"
    print(f"Запрос {index:02d} {label:<14} HTTP {status}")
    expected = 200 if index <= 5 else 429
    require(status == expected, f"{label}: ожидался HTTP {expected}, получен {status}")
    require(headers.get("X-RateLimit-Remaining") == str(max(5 - index, 0)),
            f"{label}: неожиданный остаток токенов: {headers.get('X-RateLimit-Remaining')}")
    if expected == 429:
        require(headers.get_content_type() == "application/problem+json",
                f"{label}: неверный Content-Type: {headers.get('Content-Type')}")
        require(headers.get("Retry-After") == "1", f"{label}: ожидался Retry-After: 1")
        problem = json.loads(body)
        require(problem.get("status") == 429 and problem.get("instance") == urlsplit(path).path
                and all(isinstance(problem.get(key), str) and problem[key]
                        for key in ("type", "title", "detail")), f"{label}: неверный ProblemDetails: {problem}")

print("Итог в пределах одной секунды Redis: 5 HTTP 200 и 2 HTTP 429.")
print("Оба ответа 429 содержат ProblemDetails, application/problem+json и Retry-After: 1.")
time.sleep(1.1)
status, headers, _ = get(orders)
require(status == 200 and headers.get("X-RateLimit-Remaining") == "4",
        f"После пополнения ожидались HTTP 200 и 4 токена, получен HTTP {status}.")
print("После пополнения /api/orders: HTTP 200, осталось 4 токена.")
PY
