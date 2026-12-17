#!/usr/bin/env bash
# Start all 12 QuickPay services locally (H2 files in ./data, logs in ./data/logs).
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 17)}"
mkdir -p data/logs
[ "${SKIP_BUILD:-0}" = "1" ] || mvn -q -DskipTests package
for s in api-gateway auth-service identity-service payment-gateway-service settlement-service virtual-account-service \
         payout-service invoicing-service dispute-service notification-service role-access-service audit-reporting-service; do
  nohup "$JAVA_HOME/bin/java" -Xmx256m -jar "services/$s/target/app.jar" > "data/logs/$s.log" 2>&1 &
  echo $! > "data/logs/$s.pid"
  echo "started $s"
done
echo "Gateway: http://localhost:8080/system/health (give it ~40s)"
