# Маршрутизация и масштабирование TradingCore

```mermaid
flowchart LR
  Client["Клиент или k6"] --> Ingress["Traefik Ingress"]
  Ingress -->|" /api/orders "| OS["Service Orders"]
  Ingress -->|" /api/accounts "| PS["Service Payment"]
  Ingress -->|" / и /docs "| GS["Service API Gateway"]
  OS --> O["Готовые поды Orders"]
  PS --> P["Готовые поды Payment"]
  GS --> G["Готовые поды Gateway"]
  O --> DB1[("PostgreSQL: trading_orders")]
  P --> DB2[("PostgreSQL: trading_payments")]
  O -->|"orders.created"| K["Kafka KRaft"]
  K -->|"orders.created"| P
  P -->|"reservations.completed"| K
  K -->|"reservations.completed"| O
  K --- S["Schema Registry"]
  M["Metrics Server"] --> H["HPA"]
  H -->|"2–5 в prod"| O
```

Ingress сохраняет контракт запросов ЛР3. Таймауты зондов и шаблоны ресурсов
задаются на уровне Helm. Во время контролируемого удаления пода Deployment
создаёт замену, а Ingress продолжает использовать готовые endpoints Service.
PDB применяется к добровольному выселению через Eviction API.

Этот стенд использует три отдельных процесса Kafka, но один узел k3s.
PostgreSQL, Redis и Schema Registry развёрнуты по одному экземпляру.
Профиль prod показывает горизонтальное масштабирование приложения в учебном
кластере. Для эксплуатации на нескольких машинах понадобятся распределённое
хранилище, репликация зависимостей и настройки доступа.
