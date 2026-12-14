#!/usr/bin/env bash
# Starts all Java services on your machine (infrastructure first). Needs: docker compose -f docker-compose.dev.yml up -d
# Logs go to logs/<service>.log. Stop everything with scripts/stop-local.sh
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p logs .pids
mvn -q -B -DskipTests install

start() {
  echo "Starting $1 ..."
  nohup mvn -q -pl "$1" spring-boot:run > "logs/$1.log" 2>&1 &
  echo $! > ".pids/$1.pid"
}
wait_for() {
  echo -n "Waiting for $1 on port $2 "
  for _ in $(seq 1 90); do
    if curl -fsS "http://localhost:$2/actuator/health" > /dev/null 2>&1; then echo "ok"; return; fi
    echo -n "."; sleep 2
  done
  echo "TIMEOUT (see logs/$1.log)"; exit 1
}

start discovery-server; wait_for discovery-server 8761
start config-server;    wait_for config-server 8888
for s in auth-service:8081 restaurant-service:8082 order-service:8083 payment-service:8084 notification-service:8085; do
  start "${s%%:*}"
done
start api-gateway
wait_for api-gateway 8080
echo "Everything is up. Gateway: http://localhost:8080  Eureka: http://localhost:8761  Zipkin: http://localhost:9411"
