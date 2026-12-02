# Результаты ЛР3

Прогон 2 декабря 2026 года выполнен в Docker Compose на Windows 11 / WSL2 Ubuntu.
Шлюз также отдельно собран локально с Java 21.

| Проверка | Результат |
|---|---|
| Сборка и запуск | [Сборка Compose](deploy.txt), [состояние контейнеров](final-containers.txt). Оба контейнера инициализации завершились с кодом 0. |
| Kafka KRaft и Schema Registry | [Проверка кластера](cluster.txt), [регистрация схем](schema-init.txt), [Avro и BACKWARD в Kafka UI](schema.png). У обоих топиков фактор репликации 3 и `min.insync.replicas=2`. |
| Приём заявки через шлюз | [Сквозная проверка API](api.txt). Проверены валидация, повтор POST, успешный резерв и отказ при нехватке средств. |
| Отказ брокера | [Журнал эксперимента](chaos.txt), [состояние до отказа](chaos-before.png), [Kafka UI во время отказа](chaos-during.png), [после восстановления](chaos-restored.png). Лидер партиции 0 сменился с 2 на 3. Все 123 заявки из нагрузки дошли до ACCEPTED. |
| Replay | [Журнал сброса и повторного чтения](replay-final.txt), [вывод по смещениям и балансу](replay.png). Все три смещения сброшены на 0, после обработки lag равен 0 на всех партициях. Резерв тестового счёта остался 1,00 USD. |
| Локальные проверки | [Сборка шлюза и два теста Maven](gateway-build.txt), [валидация, Avro и транзакция PostgreSQL](local-storage-avro.txt). В локальном Avro тесте HTTP транспорт Schema Registry заменён заглушкой, в Compose проверен реальный Schema Registry. |

Изображения `chaos-before.png` и `replay.png` показывают фрагменты реальных
журналов. `chaos-during.json` и `chaos-restored.json` содержат ответы API Kafka UI.
