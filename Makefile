.PHONY: deploy verify profile availability logs render lint

PROFILE ?= prod

deploy:
	bash scripts/deploy-lr4.sh "$(PROFILE)"

verify:
	bash verify.sh

profile:
	bash scripts/profile-lr4.sh hpa

availability:
	bash scripts/profile-lr4.sh availability

logs:
	bash -c 'source scripts/lr4-env.sh; k logs -l app=payment-service --all-containers=false -c app --prefix --tail=50'

render:
	@helm dependency build helm/microservices-app >&2
	@helm template tradingcore helm/microservices-app -n lab4-environment -f helm/microservices-app/values-prod.yaml

lint:
	helm dependency build helm/microservices-app
	helm lint --strict helm/microservices-app -f helm/microservices-app/values-dev.yaml
	helm lint --strict helm/microservices-app -f helm/microservices-app/values-prod.yaml
