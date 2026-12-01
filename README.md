# Лабораторная работа №2. REST API, API Gateway и Pact

Булатова Элина Эльмаровна, ДИФ11

Вариант 2. Финансовая биржа и криптоплатформа TradingCore

Перед тем как принять заявку, Order Management Service обращается к
Accounts & Billing Service. Сервис счетов проверяет остаток и резервирует нужную сумму.
Оба сервиса взяты из ЛР1 и работают на Java 21 и Spring Boot.

## Проверка по методичке

| Что проверяется | Команда и результат |
|---|---|
| Связь с ЛР1 | Ветка `lr2` продолжает `main` в этом же репозитории. [Исходная схема ЛР1](https://github.com/spacoistvie/LR1/blob/561d3942bbf2cf1957123be1c24d51074d254102/docs/architecture/c4-container.puml), [что изменилось в ЛР2](#связь-с-лр1) |
| Запуск одной командой | `make up` собирает стенд и ждёт готовности всех четырёх контейнеров. [Лог запуска](evidence/compose-up.txt) |
| API и ошибки | `make test-api` проверяет оба маршрута и Swagger UI. В логах видны ответы 400/404 в формате ProblemDetails и изменение резервов после заявок. Всего прошла 31 проверка. [Лог API](evidence/api-test-results.txt), [OpenAPI 3.1](docs/api/openapi.yaml) |
| Pact | `make test-pact` запускает два теста Consumer, которые создают Pact JSON. Затем Provider проверяет два взаимодействия из этого файла. Все четыре теста прошли. [Лог Pact](evidence/pact-test-results.txt), [Pact JSON](pacts/order-service-account-service.json) |
| Ограничение запросов | `make test-rate-limit` отправляет 20 запросов параллельно на два маршрута. В логе 5 ответов 200 и 15 ответов 429. Следующий запрос после пополнения корзины получил 200. [Лог](evidence/rate-limit-test-results.txt), [анимация](evidence/rate-limit.gif) |

## Как запустить

Нужны Docker Engine с Docker Compose v2 и свободный порт 8080. Для проверки
понадобятся `make`, `curl` и `python3`. Maven и Java 21 запускаются в контейнерах.

```bash
make up
make test-api
make test-rate-limit
make test-pact
```

Стенд можно запустить и командой `docker compose up --build --wait`.
Compose проверит готовность Redis, двух сервисов и шлюза. Для запросов
с хоста открыт только порт API Gateway.

После запуска откройте [localhost:8080/docs](http://localhost:8080/docs).
Запросы для ручного прогона есть в [коллекции HTTP-запросов](tests/tradingcore-api.http).

В примере ниже запрос на создание счёта приходит без обязательного поля
`userId`. Ответом будет `400 Bad Request` с `Content-Type: application/problem+json`.

```bash
curl -i http://localhost:8080/api/accounts \
  -H 'Content-Type: application/json' --data '{}'
```

Чтобы остановить стенд, выполните `make down`.

## Что происходит с заявкой

Для примера можно взять счёт `550e8400-e29b-41d4-a716-446655440000`. Если
выставить заявку на покупку `0.01 BTC` по `50 000 USD` за BTC, сервис
зарезервирует `500 USD`. При продаже `0.01 BTC` резерв составит `0.01 BTC`.
Заявка `LIMIT` требует положительной цены. Для покупок `MARKET`
учебный стенд считает резерв по фиксированной цене `50 000 USD/BTC`.
Счета и заявки хранятся в памяти сервисов.

| Метод и путь | Что вернёт API |
|---|---|
| `POST /api/accounts` | Новый счёт, `201` |
| `GET /api/accounts/{accountId}` | Счёт с балансами и резервами, `200` |
| `POST /api/accounts/{accountId}/hold` | Резерв в USD или BTC, `200` |
| `POST /api/orders` | Заявку после успешного резерва, `201` |
| `GET /api/orders/{orderId}` | Заявку по идентификатору, `200` |
| `GET /api/orders?accountId=…` | Список заявок по счёту, `200` |

Если повторить запрос на резервирование с тем же идентификатором заявки,
суммой и валютой, сервис вернёт исходный результат. Ошибки во входных данных
дают `400 Bad Request`. Если счёт или заявка отсутствует, сервис возвращает
`404 Not Found`. В обоих случаях тело ответа имеет тип `application/problem+json`.

Шлюз ограничивает запросы по алгоритму Token Bucket. Для одного IP оба
маршрута используют общую корзину в Redis. В ней помещается 5 токенов,
каждую секунду добавляется до 5. На запрос уходит один токен, при пустой
корзине шлюз отвечает `429`.

## Связь с ЛР1

В ЛР1 уже были сервис заявок и сервис счетов. В ЛР2 между ними появилась
REST-связь. Теперь сервис заявок может дождаться ответа от сервиса счетов
до того, как примет заявку. В терминах Pact сервис заявок выступает
потребителем (Consumer), а сервис счетов предоставляет API (Provider).
Зачем понадобилась эта связь и почему для стенда выбраны Spring Cloud Gateway
и Redis, описано в [ADR-003](docs/adr/ADR-003-lr2-rest-and-gateway.md).

- [Отчёт ЛР1](https://github.com/spacoistvie/LR1/blob/561d3942bbf2cf1957123be1c24d51074d254102/README.md)
- [Общая диаграмма с изменениями ЛР2](docs/architecture/c4-container.puml)
- [Компоненты сервиса заявок](evidence/c4-order-components.svg) и [карта контекстов](docs/architecture/context-map.cml)

![C4 Container для развёртывания ЛР2](evidence/c4-lr2.png)

В папке [evidence](evidence) есть [изображение вывода Pact](evidence/pact.png).
Оно и анимация с ответами 429 сделаны по логам прогонов.
