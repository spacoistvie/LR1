# TradingCore после ЛР3

```mermaid
flowchart LR
    Client["Клиент"] --> Gateway["API Gateway"]
    Gateway --> Redis["Redis / лимит"]
    Gateway --> Orders["Order Service"]
    Gateway --> Payments["Payment Service"]
    Orders --- OrdersDB[("PostgreSQL / trading_orders")]
    Payments --- PaymentsDB[("PostgreSQL / trading_payments")]
    Orders --> Created["orders.created"]
    Created --> Payments
    Payments --> Completed["reservations.completed"]
    Completed --> Orders
    Created --- Kafka["Kafka / 3 узла KRaft"]
    Completed --- Kafka
    Registry["Schema Registry"] --- Kafka
    UI["Kafka UI"] --- Kafka
    UI --- Registry
```

Внешние REST-маршруты и лимит по IP унаследованы из ЛР2. Orders не
открывает HTTP-соединение с Payment. Группы `payment-group` и `order-results`
читают разные топики. Потребитель подтверждает смещение после транзакции.
Если подтверждение не дошло, контролируемый повтор безопасен для данных.

В учебном режиме таблица outbox опрашивается небольшими порциями. Отправка
имеет конечное время ожидания и при отказе оставляет запись для следующей
попытки. При двух недоступных брокерах кластер не обещает подтверждать
новые записи. Заявки остаются PENDING до восстановления достаточного ISR.
Невалидное сообщение не пропускается автоматически: обработчик повторяет
его со старого смещения. Для эксплуатации понадобятся метрики отставания,
изолированная обработка неисправимых сообщений и аутентификация.
