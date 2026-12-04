#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/lr4-env.sh"
profile=${1:-prod}
[[ "$profile" == dev || "$profile" == prod ]] || exit 2
for tool in docker k3d kubectl helm curl openssl; do command -v "$tool" >/dev/null; done
registry=tradingcore-registry
if ! k3d registry list --no-headers | awk '{print $1}' | grep -Fxq "k3d-$registry"; then
    k3d registry create "$registry" --port 127.0.0.1:5054
fi
if ! k3d cluster list --no-headers | awk '{print $1}' | grep -Fxq "$CLUSTER"; then
    k3d cluster create "$CLUSTER" --image rancher/k3s:v1.32.5-k3s1 \
        --registry-use "k3d-$registry:5054" --port "127.0.0.1:$INGRESS_PORT:80@loadbalancer" \
        --wait --timeout 240s
fi
k3d cluster start "$CLUSTER"
k create namespace "$NAMESPACE" --dry-run=client -o yaml | k apply -f -
if ! k get secret tradingcore-db >/dev/null 2>&1; then
    k create secret generic tradingcore-db --from-literal=password="$(openssl rand -hex 20)"
fi
cd "$ROOT"
tag=${IMAGE_TAG:-$(git rev-parse --short HEAD 2>/dev/null || date +%s)-$(date +%s)}
for entry in events:events api-gateway:gateway; do
    component=${entry%:*}
    image=127.0.0.1:5054/tradingcore-${entry#*:}:$tag
    docker build -f "src/$component/Dockerfile" -t "$image" .
    docker push "$image"
done
helm dependency build "$CHART"
helm upgrade --install "$RELEASE" "$CHART" --kube-context "$CONTEXT" -n "$NAMESPACE" \
    -f "$CHART/values-$profile.yaml" --set-string imageTag="$tag" \
    --set-string ingress.host="$INGRESS_HOST" --wait --wait-for-jobs --timeout 12m
kubectl --context "$CONTEXT" wait --for=condition=Available apiservice/v1beta1.metrics.k8s.io --timeout=180s
"$ROOT/verify.sh"
