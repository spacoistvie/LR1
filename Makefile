COMPOSE ?= docker compose
MAVEN_IMAGE ?= maven:3.9.11-eclipse-temurin-21
PACT_RUN = docker run --rm -e pact_do_not_track=true -v "$(CURDIR):/workspace" -v tradingcore-lr2-maven:/root/.m2

.PHONY: up down build logs test-api test-rate-limit test-pact test-pact-consumer test-pact-provider build-docs lint

up:
	$(COMPOSE) up --build --detach --wait

down:
	$(COMPOSE) down

build:
	$(COMPOSE) build

logs:
	$(COMPOSE) logs -f

test-api:
	bash scripts/test-api.sh

test-rate-limit:
	COMPOSE="$(COMPOSE)" bash scripts/test-rate-limit.sh

test-pact-consumer:
	$(PACT_RUN) -w /workspace/src/order-service $(MAVEN_IMAGE) mvn -B -ntp clean test -Dtest=AccountServicePactConsumerTest
	cp src/order-service/target/pacts/order-service-account-service.json pacts/order-service-account-service.json

test-pact-provider:
	$(PACT_RUN) -w /workspace/src/account-service $(MAVEN_IMAGE) mvn -B -ntp test -Dtest=AccountServicePactProviderTest

test-pact: test-pact-consumer
	$(MAKE) test-pact-provider

build-docs:
	python3 scripts/build-docs.py

lint:
	sh scripts/lint.sh
