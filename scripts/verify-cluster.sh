#!/usr/bin/env bash
set -euo pipefail
broker="${1:-1}"
for topic in orders.created reservations.completed; do
    description=$(docker compose exec -T "kafka-$broker" kafka-topics \
        --bootstrap-server "localhost:909$broker" --describe --topic "$topic")
    printf '%s\n' "$description"
    grep -Eq 'ReplicationFactor:[[:space:]]*3' <<< "$description"
    grep -Eq 'min.insync.replicas=2' <<< "$description"
    awk '{for(i=1;i<=NF;i++) if(tolower($i)=="isr:"){n++; if(split($(i+1),x,",")!=3) bad=1}} END{exit(n!=3 || bad)}' <<< "$description"
    curl -fsS "http://127.0.0.1:8081/subjects/$topic-value/versions/latest"
    printf '\n'
    curl -fsS "http://127.0.0.1:8081/config/$topic-value" | grep BACKWARD
done
curl -fsS --max-time 10 http://127.0.0.1:8090/api/clusters
printf '\nKafka UI, Schema Registry и три ISR в каждой партиции проверены.\n'
