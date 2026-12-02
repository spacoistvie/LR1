.PHONY: deploy up down verify logs load chaos replay test-api test-rate-limit build-docs lint

deploy up:
	docker compose up --build --detach --wait --wait-timeout 240

down:
	docker compose down

verify:
	bash scripts/verify-cluster.sh

logs:
	docker compose logs --tail=100 order-service payment-service kafka-init schema-init

load:
	python3 tests/load/load.py

chaos:
	python3 scripts/scenarios.py chaos

replay:
	python3 scripts/scenarios.py replay

test-api:
	bash scripts/test-api.sh

test-rate-limit:
	bash scripts/test-rate-limit.sh

build-docs:
	python3 scripts/build-docs.py

lint:
	sh scripts/lint.sh
