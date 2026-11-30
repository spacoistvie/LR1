#!/usr/bin/env bash
set -euo pipefail

gateway="http://127.0.0.1:8080"
account="550e8400-e29b-41d4-a716-446655440000"
test_dir=$(mktemp -d)
trap 'rm -r "$test_dir"' EXIT

printf 'TradingCore | Token Bucket в Redis\n'
printf 'Один IP, общий лимит маршрутов: 5 запросов/с, ёмкость 5.\n\n'
sleep 1
pids=()
for i in $(seq 1 20); do
    if (( i % 2 == 0 )); then
        url="$gateway/api/accounts/$account"
    else
        url="$gateway/api/orders?accountId=$account"
    fi
    curl --silent --show-error --max-time 10 -D "$test_dir/$i.headers" \
        -o "$test_dir/$i.body" -w '%{http_code}' "$url" > "$test_dir/$i.status" &
    pids+=("$!")
done
for pid in "${pids[@]}"; do
    wait "$pid"
done

python3 - "$test_dir" <<'PY'
import json, sys
from pathlib import Path

directory = Path(sys.argv[1])
counts = {200: 0, 429: 0}
example = None
for i in range(1, 21):
    status = int((directory / f"{i}.status").read_text())
    route = "/api/accounts" if i % 2 == 0 else "/api/orders"
    print(f"Запрос {i:02d}  {route:<14} HTTP {status}")
    assert status in counts, f"Неожиданный HTTP {status}"
    counts[status] += 1
    if status == 429:
        headers = (directory / f"{i}.headers").read_text().lower()
        assert "content-type: application/problem+json" in headers, headers
        assert "retry-after: 1" in headers, headers
        problem = json.loads((directory / f"{i}.body").read_text())
        assert problem["status"] == 429 and problem["instance"].startswith(route), problem
        example = problem

assert all(counts.values()), f"Ожидались и HTTP 200, и HTTP 429: {counts}"
assert counts[200] <= 10, f"Два маршрута должны расходовать общий лимит: {counts}"
print(f"\nИтог: {counts[200]} HTTP 200, {counts[429]} HTTP 429.")
print(f"ProblemDetails: {example['title']}, status={example['status']}")
PY

sleep 1
code=$(curl --silent --show-error --max-time 10 -o /dev/null -w '%{http_code}' "$gateway/api/accounts/$account")
[[ "$code" == 200 ]]
printf 'После пополнения корзины: HTTP %s.\n' "$code"
