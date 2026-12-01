# Лабораторная работа №2. REST API, API Gateway и Pact

**Автор** — Булатова Элина Эльмаровна, ДИФ11

**Вариант 2** — финансовая биржа / криптоплатформа TradingCore

ЛР2 продолжает ЛР1 в этом репозитории. **Order Management Service** принимает
заявки и вызывает **Accounts & Billing Service**, чтобы проверить счёт и
зарезервировать средства. Оба сервиса реализованы на Java 21 и Spring Boot.

## Проверка по методичке

| Критерий | Что проверить |
|---|---|
| Связь с ЛР1 | Ветка `lr2` продолжает `main`. Названия и назначение сервисов сохранены. [Исходная схема ЛР1](https://github.com/spacoistvie/LR1/blob/561d3942bbf2cf1957123be1c24d51074d254102/docs/architecture/c4-container.puml), [изменения архитектуры](#связь-с-лр1) |
| Запуск одной командой | `make up` собирает стенд и дожидается готовности четырёх контейнеров. [Лог запуска](evidence/compose-up.txt) |
| Маршруты, OpenAPI и ошибки | `make test-api` проверяет оба маршрута, Swagger UI, ошибки 400/404 в формате ProblemDetails и изменение резервов. **31 проверка прошла.** [Лог API](evidence/api-test-results.txt), [OpenAPI 3.1](docs/api/openapi.yaml) |
| Контрактные тесты | `make test-pact` сначала генерирует Pact JSON через два Consumer-теста, затем проверяет оба взаимодействия на Provider. **4 теста прошли.** [Лог Pact](evidence/pact-test-results.txt), [Pact JSON](pacts/order-service-account-service.json) |
| Ограничение запросов | `make test-rate-limit` отправляет 20 параллельных запросов на оба маршрута. В сохранённом прогоне шлюз вернул **5 ответов 200 и 15 ответов 429**, после пополнения корзины снова вернул 200. [Лог](evidence/rate-limit-test-results.txt), [анимация](evidence/rate-limit.gif) |

## Запуск и проверка

Для запуска нужны Docker Engine с Docker Compose v2 и свободный локальный
порт 8080. Команды проверки используют `make`, `curl` и `python3`. Maven
и Java 21 запускаются в контейнерах.

```bash
make up
make test-api
make test-rate-limit
make test-pact
```

Эквивалент запуска без Make — `docker compose up --build --wait`.
Compose проверяет готовность Redis, обоих сервисов и шлюза. Снаружи
доступен только API Gateway.

Swagger UI доступен по адресу [localhost:8080/docs](http://localhost:8080/docs).
Для ручной проверки подойдёт [коллекция HTTP-запросов](tests/tradingcore-api.http).
Чтобы увидеть ошибку валидации, отправьте пустой JSON-объект.
Сервис вернёт `400 Bad Request` и `Content-Type: application/problem+json`,
поскольку поле `userId` обязательно.

```bash
curl -i http://localhost:8080/api/accounts \
  -H 'Content-Type: application/json' --data '{}'
```

Команда `make down` останавливает стенд.

## API и бизнес-сценарий

| Метод и путь | Результат |
|---|---|
| `POST /api/accounts` | Создание счёта, `201` |
| `GET /api/accounts/{accountId}` | Состояние счёта и величины резервов, `200` |
| `POST /api/accounts/{accountId}/hold` | Резервирование USD или BTC, `200` |
| `POST /api/orders` | Приём заявки после успешного резерва, `201` |
| `GET /api/orders/{orderId}` | Получение заявки, `200` |
| `GET /api/orders?accountId=…` | Список заявок по счёту, `200` |

Пример для демонстрационного счёта `550e8400-e29b-41d4-a716-446655440000`.
Покупка `0.01 BTC` по `50 000 USD` резервирует `500 USD`. Продажа
`0.01 BTC` резервирует `0.01 BTC`. Для заявки `LIMIT` требуется
положительная цена. Для расчёта резерва покупок `MARKET` в учебном стенде
используется фиксированная оценка `50 000 USD/BTC`. Состояние счетов и заявок
хранится в памяти сервисов.

Повторный вызов холда с теми же идентификатором заявки, суммой и валютой
возвращает исходный результат. Ошибки входных данных возвращают
`400 Bad Request`, отсутствие счёта или заявки — `404 Not Found`.
Тела ошибок используют `application/problem+json`.

Token Bucket хранит в Redis общую корзину для обоих API-маршрутов с ключом
по IP клиента, пополнением 5 токенов в секунду и ёмкостью 5. На запрос
расходуется один токен. При пустой корзине шлюз возвращает `429`.

## Связь с ЛР1

В исходной модели **Order Management Service** отвечает за приём и валидацию
заявок, **Accounts & Billing Service** — за счета и балансы. В ЛР2 между ними
добавлен синхронный REST-вызов для проверки счёта и резервирования средств до
приёма заявки. Сервис заявок выступает потребителем (Consumer), сервис счетов
предоставляет API (Provider). Причина добавления связи и выбор Spring Cloud
Gateway с Redis для учебного стенда описаны в [ADR-003](docs/adr/ADR-003-lr2-rest-and-gateway.md).

- [Отчёт ЛР1](https://github.com/spacoistvie/LR1/blob/561d3942bbf2cf1957123be1c24d51074d254102/README.md)
- [Общая диаграмма с изменениями ЛР2](docs/architecture/c4-container.puml)
- [Компоненты сервиса заявок](evidence/c4-order-components.svg) и [карта контекстов](docs/architecture/context-map.cml)

![C4 Container для развёртывания ЛР2](evidence/c4-lr2.png)

В папке [evidence](evidence) также есть [изображение вывода Pact](evidence/pact.png).
Оно и анимация ограничения запросов сделаны по фактическим прогонам.
