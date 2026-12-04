#!/usr/bin/env bash
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
CLUSTER=${CLUSTER:-tradingcore-lr4}
CONTEXT=${CONTEXT:-k3d-$CLUSTER}
NAMESPACE=${NAMESPACE:-lab4-environment}
RELEASE=${RELEASE:-tradingcore}
INGRESS_PORT=${INGRESS_PORT:-18080}
INGRESS_HOST=${INGRESS_HOST:-api.local}
BASE_URL=${BASE_URL:-http://127.0.0.1:$INGRESS_PORT}
CHART="$ROOT/helm/microservices-app"
[[ -n "$NAMESPACE" && "$NAMESPACE" != default && "$NAMESPACE" != kube-* ]] || {
    echo "Use a dedicated lab namespace." >&2
    exit 2
}
k() { kubectl --context "$CONTEXT" -n "$NAMESPACE" "$@"; }
