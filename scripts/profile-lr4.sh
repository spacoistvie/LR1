#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/lr4-env.sh"
mode=${1:-hpa}
[[ "$mode" == hpa || "$mode" == availability ]] || exit 2
out=${2:-"$ROOT/evidence/lr4"}
mkdir -p "$out"
run="lr4-$mode-$(date +%s)"
cm="$run-script"
k get hpa order-service >/dev/null
k create configmap "$cm" --from-file=load.js="$ROOT/tests/load/lr4.js"
trap 'k delete job "$run" --ignore-not-found; k delete configmap "$cm" --ignore-not-found' EXIT
k apply -f - <<YAML
apiVersion: batch/v1
kind: Job
metadata:
  name: $run
spec:
  backoffLimit: 0
  activeDeadlineSeconds: 360
  template:
    spec:
      restartPolicy: Never
      automountServiceAccountToken: false
      containers:
        - name: k6
          image: grafana/k6:0.58.0
          args: [run, /scripts/load.js]
          env:
            - {name: TARGET, value: "${K6_TARGET:-http://traefik.kube-system.svc.cluster.local}"}
            - {name: INGRESS_HOST, value: "$INGRESS_HOST"}
            - {name: MODE, value: "$mode"}
          volumeMounts:
            - {name: scripts, mountPath: /scripts}
      volumes:
        - name: scripts
          configMap: {name: $cm}
YAML
for attempt in {1..30}; do
    [[ -n "$(k get pod -l "job-name=$run" -o name)" ]] && break
    if (( attempt == 30 )); then echo "k6 pod was not created" >&2; exit 1; fi
    sleep 2
done
k wait pod -l "job-name=$run" --for=condition=Ready --timeout=120s
min=$(k get hpa order-service -o jsonpath='{.spec.minReplicas}')
limit=$(k get hpa order-service -o jsonpath='{.spec.metrics[0].resource.target.averageUtilization}')
k logs -f "job/$run" > "$out/$mode-k6.txt" 2>&1 &
log_pid=$!
printf 'timestamp,cpu_pct,target_pct,replicas,desired\n' > "$out/$mode-hpa.csv"
peak=0
above=false
deleted=false
begin=$(date +%s)
while (( $(date +%s) - begin < 340 )); do
    row=$(k get hpa order-service -o jsonpath='{range .status.currentMetrics[*]}{.resource.current.averageUtilization}{end},{.status.currentReplicas},{.status.desiredReplicas}')
    IFS=, read -r cpu current desired <<< "$row"
    printf '%s,%s,%s,%s,%s\n' "$(date -u +%FT%TZ)" "$cpu" "$limit" "$current" "$desired" | tee -a "$out/$mode-hpa.csv"
    if [[ "$current" =~ ^[0-9]+$ ]] && (( current > peak )); then peak=$current; fi
    if [[ "$cpu" =~ ^[0-9]+$ ]] && (( cpu > limit )); then above=true; fi
    if [[ "$mode" == availability && "$deleted" == false ]] && (( $(date +%s) - begin >= 55 )); then
        pod=$(k get pod -l app=order-service --field-selector=status.phase=Running -o jsonpath='{.items[0].metadata.name}')
        printf 'Delete one Orders pod during k6 traffic: %s\n' "$pod" | tee "$out/availability-deletion.txt"
        k delete pod "$pod" --wait=false | tee -a "$out/availability-deletion.txt"
        deleted=true
    fi
    job=$(k get job "$run" -o jsonpath='{.status.conditions[?(@.status=="True")].type}')
    case " $job " in
        *" Failed "*|*" FailureTarget "*) cat "$out/$mode-k6.txt"; exit 1 ;;
        *" Complete "*) break ;;
    esac
    sleep 5
done
wait "$log_pid" || true
cat "$out/$mode-k6.txt"
[[ " $job " == *" Complete "* ]]
if [[ "$mode" == availability ]]; then
    [[ "$deleted" == true ]]
    k rollout status deployment/order-service --timeout=120s
else
    [[ "$above" == true && "$peak" -gt "$min" ]] || { echo "No verified scale-up" >&2; exit 1; }
    for attempt in {1..48}; do
        row=$(k get hpa order-service -o jsonpath='{range .status.currentMetrics[*]}{.resource.current.averageUtilization}{end},{.status.currentReplicas},{.status.desiredReplicas}')
        IFS=, read -r cpu current desired <<< "$row"
        printf '%s,%s,%s,%s,%s\n' "$(date -u +%FT%TZ)" "$cpu" "$limit" "$current" "$desired" | tee -a "$out/$mode-hpa.csv"
        [[ "$current" == "$min" && "$desired" == "$min" ]] && exit 0
        sleep 5
    done
    echo "Replicas did not return to minimum" >&2
    exit 1
fi
