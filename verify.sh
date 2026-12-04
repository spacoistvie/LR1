#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/scripts/lr4-env.sh"
for app in order-service payment-service api-gateway; do
    k rollout status "deployment/$app" --timeout=180s
    k wait pod -l "app=$app,app.kubernetes.io/instance=$RELEASE" --for=condition=Ready --timeout=120s
    k get pods -l "app=$app,app.kubernetes.io/instance=$RELEASE" --field-selector=status.phase=Running
done
k get pods -l "app.kubernetes.io/instance=$RELEASE" --field-selector=status.phase=Running
k get ingress,hpa,pdb
for route in /openapi.yaml /api/accounts/550e8400-e29b-41d4-a716-446655440000 '/api/orders?accountId=550e8400-e29b-41d4-a716-446655440000'; do
    code=$(curl -fsS -o /dev/null -w '%{http_code}' --max-time 8 -H "Host: $INGRESS_HOST" "$BASE_URL$route")
    [[ "$code" == 200 ]]
    printf 'Ingress %s HTTP %s\n' "$route" "$code"
done
BASE_URL="$BASE_URL" INGRESS_HOST="$INGRESS_HOST" python3 "$ROOT/tests/lr4-smoke.py"
