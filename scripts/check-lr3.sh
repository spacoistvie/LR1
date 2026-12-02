#!/usr/bin/env bash
set -euo pipefail

logs="${1:-evidence/lr3}"
mkdir -p "$logs"
export COMPOSE_ANSI=never COMPOSE_PROGRESS=plain
trap 'docker compose ps -a > "$logs/containers.txt"; docker compose logs --no-color --tail=120 > "$logs/compose-services.txt"' EXIT

docker compose up --build --detach --wait --wait-timeout 240 2>&1 | tee "$logs/deploy.txt"
for attempt in {1..15}; do
    if bash scripts/verify-cluster.sh > "$logs/cluster.txt" 2>&1; then
        break
    fi
    if (( attempt == 15 )); then
        cat "$logs/cluster.txt"
        exit 1
    fi
    sleep 3
done
cat "$logs/cluster.txt"
bash scripts/test-api.sh 2>&1 | tee "$logs/api.txt"
python3 scripts/scenarios.py chaos 2>&1 | tee "$logs/chaos.txt"
for attempt in {1..15}; do
    if bash scripts/verify-cluster.sh > "$logs/cluster-restored.txt" 2>&1; then
        break
    fi
    if (( attempt == 15 )); then
        cat "$logs/cluster-restored.txt"
        exit 1
    fi
    sleep 3
done
python3 scripts/scenarios.py replay 2>&1 | tee "$logs/replay.txt"
