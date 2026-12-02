#!/usr/bin/env bash
set -euo pipefail
for topic in orders.created reservations.completed; do
    kafka-topics --bootstrap-server "$BOOTSTRAP" --create --if-not-exists \
        --topic "$topic" --partitions 3 --replication-factor 3 \
        --config min.insync.replicas=2
    kafka-topics --bootstrap-server "$BOOTSTRAP" --describe --topic "$topic"
done
