# Реестр архитектурных решений (ADRs)

Формат: **MADR** (Markdown Any Decision Records). Статусы: `accepted` — принято,
`proposed` — на обсуждении, `rejected` — отклонено, `superseded` — заменено
более поздним ADR.

| ID | Название | Статус | Дата |
|---|---|---|---|
| [ADR-001-architecture-as-code.md](./ADR-001-architecture-as-code.md) | Architecture-as-Code: исходники диаграмм в Git, решения в MADR | accepted | 2026-09-21 |
| [ADR-002-service-decomposition.md](./ADR-002-service-decomposition.md) | Микросервисная декомпозиция, Database-per-Service, Kafka как Published Language | accepted | 2026-09-21 |
| [ADR-003-lr2-rest-and-gateway.md](./ADR-003-lr2-rest-and-gateway.md) | REST между заявками и счетами, шлюз и Redis в ЛР2 | accepted | 2026-11-30 |

## Обозначения последствий

* `+` — положительные последствия;
* `−` — отрицательные риски/издержки;
* `○` — нейтральные последствия.
