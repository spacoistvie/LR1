#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
gateway="http://127.0.0.1:8080"
test_dir=$(mktemp -d)
trap 'rm -r "$test_dir"' EXIT
body="$test_dir/body"
headers="$test_dir/headers"
passed=0

check() {
    local status="$1" label="$2"
    shift 2
    local actual
    actual=$(curl --silent --show-error --max-time 10 -D "$headers" -o "$body" -w '%{http_code}' "$@")
    if [[ "$actual" != "$status" ]]; then
        printf '[FAIL] %s — HTTP %s (ожидался %s)\n' "$label" "$actual" "$status" >&2
        cat "$body" >&2
        exit 1
    fi
    if [[ "$status" == 4* ]]; then
        tr -d '\r' < "$headers" | grep -Eqi '^content-type: application/problem\+json([[:space:]]*;|[[:space:]]*$)'
        python3 - "$body" "$status" "${!#}" <<'PY'
import json, sys
from urllib.parse import urlsplit

with open(sys.argv[1]) as response:
    problem = json.load(response)
assert problem["status"] == int(sys.argv[2]), problem
assert all(isinstance(problem.get(key), str) and problem[key]
           for key in ("type", "title", "detail", "instance")), problem
assert problem["instance"] == urlsplit(sys.argv[3]).path, problem
PY
        if [[ "$status" == 405 ]]; then
            tr -d '\r' < "$headers" | grep -Eqi '^allow:.*[ ,]POST([ ,]|$)'
        fi
    fi
    printf '[PASS] %s — HTTP %s\n' "$label" "$actual"
    passed=$((passed + 1))
}

post() {
    local status="$1" label="$2" path="$3" payload="$4"
    check "$status" "$label" -H 'Content-Type: application/json' --data-binary "$payload" "$gateway$path"
}

field() {
    python3 -c 'import json, sys; print(json.load(sys.stdin)[sys.argv[1]])' "$1" < "$body"
}

printf 'TradingCore | API и валидация через Gateway\n\n'
check 200 'Swagger UI /docs' -L "$gateway/docs"
grep -q 'Swagger UI' "$body"
check 200 'Каноническая спецификация OpenAPI' "$gateway/openapi.yaml"
cmp "$body" docs/api/openapi.yaml
check 200 'Swagger UI загружает /openapi.yaml' "$gateway/v3/api-docs/swagger-config"
[[ "$(field url)" == /openapi.yaml ]]

sleep 1.1
post 201 'Создание отдельного счёта для прогона' /api/accounts \
    '{"userId":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","initialFiat":5000,"initialCrypto":0.5}'
account_id=$(field id)
account="/api/accounts/$account_id"
check 200 'Получение счёта' "$gateway$account"
check 400 'UUID неверного формата' "$gateway/api/accounts/invalid-uuid"
check 400 'Сокращённый UUID не соответствует OpenAPI' "$gateway/api/accounts/1-1-1-1-1"
check 404 'Счёт отсутствует' "$gateway/api/accounts/00000000-0000-0000-0000-000000000000"

sleep 1.1
post 400 'Повреждённый JSON' /api/accounts '{"userId":'
post 400 'Пропущено обязательное поле' /api/accounts '{"initialFiat":0}'
post 400 'Строка вместо числа' /api/accounts '{"userId":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","initialFiat":"5"}'
post 400 'Явный null в начальном балансе' /api/accounts '{"userId":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","initialFiat":null}'
post 400 'Отрицательный начальный баланс' /api/accounts '{"userId":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","initialFiat":-1}'

sleep 1.1
post 400 'Неканонический UUID в теле запроса' /api/accounts '{"userId":"AAAAAAAAAAAAAAAAAAAAAA=="}'
post 400 'Валюта с пробелами вне перечисления' "$account/hold" \
    '{"orderId":"11111111-2222-3333-4444-555555555555","amount":0.01,"currency":" USD "}'
check 200 'Пустой список заявок нового счёта' "$gateway/api/orders?accountId=$account_id"
python3 -c 'import json, sys; assert json.load(sys.stdin) == []' < "$body"

sleep 1.1
post 400 'Валюта вне перечисления' "$account/hold" \
    '{"orderId":"11111111-2222-3333-4444-555555555555","amount":0.01,"currency":"EUR"}'
post 400 'Число вместо валюты' "$account/hold" \
    '{"orderId":"11111111-2222-3333-4444-555555555555","amount":0.01,"currency":0}'
post 400 'Нулевая сумма холда' "$account/hold" \
    '{"orderId":"11111111-2222-3333-4444-555555555555","amount":0,"currency":"USD"}'
post 400 'Недостаточно средств' "$account/hold" \
    '{"orderId":"11111111-2222-3333-4444-555555555556","amount":999999999,"currency":"USD"}'
post 200 'Холд суммы 0.001, разрешённой OpenAPI' "$account/hold" \
    '{"orderId":"11111111-2222-3333-4444-555555555555","amount":0.001,"currency":"BTC"}'

sleep 1.1
order_data=$(printf '{"accountId":"%s","symbol":"BTC/USD","side":"BUY","type":"LIMIT","quantity":0.01,"price":50000}' "$account_id")
post 201 'Создание BUY с холдом USD через внутренний REST' /api/orders "$order_data"
buy_id=$(field id)
[[ "$(field status)" == ACCEPTED ]]
check 200 'Получение созданной заявки' "$gateway/api/orders/$buy_id"
[[ "$(field id)" == "$buy_id" ]]

hold=$(printf '{"orderId":"%s","amount":500,"currency":"USD"}' "$buy_id")
post 200 'Тот же orderId возвращает исходный холд' "$account/hold" "$hold"
[[ "$(field remainingBalance)" == 4500.0 || "$(field remainingBalance)" == 4500 ]]
check 200 'Проверка баланса после повторного запроса' "$gateway$account"
[[ "$(field heldFiat)" == 500.0 || "$(field heldFiat)" == 500 ]]
check 200 'Список заявок по счёту' "$gateway/api/orders?accountId=$account_id"
python3 - "$body" "$buy_id" <<'PY'
import json, sys

with open(sys.argv[1]) as response:
    orders = json.load(response)
assert [order["id"] for order in orders] == [sys.argv[2]], orders
PY

sleep 1.1
order_data=$(printf '{"accountId":"%s","symbol":"BTC/USD","side":"SELL","type":"LIMIT","quantity":0.01,"price":50000}' "$account_id")
post 201 'Создание SELL с холдом BTC' /api/orders "$order_data"
check 200 'Холд 0.001 BTC плюс 0.01 BTC за SELL' "$gateway$account"
[[ "$(field heldCrypto)" == 0.011 ]]
post 400 'Заявка без accountId' /api/orders '{"symbol":"BTC/USD","side":"BUY","type":"MARKET","quantity":0.01}'
post 400 'SELL LIMIT без price' /api/orders \
    "$(printf '{"accountId":"%s","symbol":"BTC/USD","side":"SELL","type":"LIMIT","quantity":0.01}' "$account_id")"
check 404 'Заявка отсутствует' "$gateway/api/orders/00000000-0000-0000-0000-000000000000"

sleep 1.1
check 405 'Accounts: неподдерживаемый метод PATCH' -X PATCH "$gateway/api/accounts"
check 405 'Orders: неподдерживаемый метод PATCH' -X PATCH "$gateway/api/orders"
check 415 'Accounts: неподдерживаемый Content-Type' -H 'Content-Type: text/plain' --data-binary '{}' "$gateway/api/accounts"
check 415 'Orders: неподдерживаемый Content-Type' -H 'Content-Type: text/plain' --data-binary '{}' "$gateway/api/orders"

order_with_field() {
    local key="$1" value="$2"
    python3 -c 'import json, sys; order = json.loads(sys.argv[1]); order[sys.argv[2]] = json.loads(sys.argv[3]); print(json.dumps(order))' \
        "$order_data" "$key" "$value"
}

sleep 1.1
post 400 'Числовой side' /api/orders "$(order_with_field side 0)"
post 400 'Числовой type' /api/orders "$(order_with_field type 0)"
post 400 'Строковый порядковый номер вместо side' /api/orders "$(order_with_field side '"0"')"
post 400 'Строковый порядковый номер вместо type' /api/orders "$(order_with_field type '"0"')"
post 400 'Неизвестный side' /api/orders "$(order_with_field side '"HOLD"')"

sleep 1.1
post 400 'Число вместо symbol' /api/orders "$(order_with_field symbol 123)"
post 400 'Строка вместо quantity' /api/orders "$(order_with_field quantity '"0.01"')"
post 400 'Логическое значение вместо price' /api/orders "$(order_with_field price true)"
post 400 'Массив вместо type' /api/orders "$(order_with_field type '["LIMIT"]')"
post 400 'Объект вместо accountId' /api/orders "$(order_with_field accountId '{}')"

sleep 1.1
post 400 'Некорректный UUID в теле заявки' /api/orders "$(order_with_field accountId '"invalid-uuid"')"
post 400 'Сокращённый UUID в теле заявки' /api/orders "$(order_with_field accountId '"1-1-1-1-1"')"
post 400 'Base64 вместо UUID в теле заявки' /api/orders "$(order_with_field accountId '"AAAAAAAAAAAAAAAAAAAAAA=="')"
check 400 'Сокращённый UUID в пути заявки' "$gateway/api/orders/1-1-1-1-1"
check 400 'Некорректный UUID в query-параметре' "$gateway/api/orders?accountId=invalid-uuid"

sleep 1.1
check 400 'Сокращённый UUID в query-параметре' "$gateway/api/orders?accountId=1-1-1-1-1"
check 400 'Некорректный UUID в пути заявки' "$gateway/api/orders/invalid-uuid"
post 400 'Число вместо UUID в теле заявки' /api/orders "$(order_with_field accountId 123)"
post 400 'Повреждённый JSON заявки' /api/orders '{"accountId":'
post 400 'Лишний JSON после тела заявки' /api/orders "$order_data {}"

sleep 1.1
check 404 'Неизвестный маршрут шлюза' "$gateway/api/unknown-route"
post 400 'Лишнее поле в счёте' /api/accounts '{"userId":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","extra":true}'
post 400 'Лишнее поле в резерве' "$account/hold" \
    '{"orderId":"11111111-2222-3333-4444-555555555555","amount":0.01,"currency":"USD","extra":true}'
post 400 'Лишнее поле в заявке' /api/orders "$(order_with_field extra 'true')"
post 400 'Для MARKET нельзя передавать цену' /api/orders "$(order_with_field type '"MARKET"')"

sleep 1.1
order_data=$(printf '{"accountId":"%s","symbol":"BTC/USD","side":"BUY","type":"LIMIT","quantity":0.01,"price":100}' "$account_id")
idem="test-$account_id"
check 201 'Создание заявки с ключом повтора' -H "Idempotency-Key: $idem" \
    -H 'Content-Type: application/json' --data-binary "$order_data" "$gateway/api/orders"
idempotent_order=$(field id)
check 201 'Повтор с тем же ключом и телом' -H "Idempotency-Key: $idem" \
    -H 'Content-Type: application/json' --data-binary "$order_data" "$gateway/api/orders"
[[ "$(field id)" == "$idempotent_order" ]]
check 409 'Повтор ключа с другим телом' -H "Idempotency-Key: $idem" \
    -H 'Content-Type: application/json' --data-binary "$(order_with_field quantity 0.02)" "$gateway/api/orders"
post 400 'Отказ Accounts сохраняет смысл ошибки' /api/orders "$(order_with_field quantity 999999)"
[[ "$(field type)" == https://tradingcore.io/errors/insufficient-funds ]]
[[ "$(field detail)" == "Insufficient USD balance."* ]]
check 200 'Резерв по повторённой заявке списан один раз' "$gateway$account"
[[ "$(field heldFiat)" == 501.0 || "$(field heldFiat)" == 501.00 || "$(field heldFiat)" == 501 ]]

printf '\nИтог: %d запросов прошли, 0 ошибок.\n' "$passed"
