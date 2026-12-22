#!/usr/bin/env bash
# Firma y envía un evento de custodia, como lo haría el proveedor.
#
#   scripts/custody-event.sh <tipo> <direccion_destino> <confirmaciones> [monto] [tx_hash] [event_id]
#
# Tipos: TRANSFER_DETECTED, CONFIRMATIONS_UPDATED, TRANSFER_REORGED.
# Variables opcionales: BASE_URL, NETWORK, ASSET, FROM_ADDRESS.
set -euo pipefail
cd "$(dirname "$0")/.."

[ $# -ge 3 ] || { sed -n '2,7s/^# \{0,1\}//p' "$0" >&2; exit 2; }

secret=${CUSTODY_WEBHOOK_SECRET:-$(sed -n 's/^CUSTODY_WEBHOOK_SECRET=//p' .env | tr -d '\r')}
: "${secret:?falta CUSTODY_WEBHOOK_SECRET en .env}"

type=$1 to=$2 confirmations=$3
amount=${4:-1000000}
tx_hash=${5:-0x$(openssl rand -hex 32)}
event_id=${6:-evt-$(openssl rand -hex 8)}
from=${FROM_ADDRESS:-0x2222222222222222222222222222222222222222}

body=$(printf '{"event_id":"%s","event_type":"%s","network":"%s","tx_hash":"%s","log_index":0,"from_address":"%s","to_address":"%s","asset":"%s","amount":"%s","block_number":21000000,"confirmations":%s,"occurred_at":"%s"}' \
  "$event_id" "$type" "${NETWORK:-ETHEREUM}" "$tx_hash" "$from" "$to" "${ASSET:-USDC}" "$amount" "$confirmations" \
  "$(date -u +%Y-%m-%dT%H:%M:%SZ)")

# La firma cubre "<timestamp>.<cuerpo exacto>".
timestamp=$(date +%s)
signature=$(printf '%s.%s' "$timestamp" "$body" | openssl dgst -sha256 -hmac "$secret" | sed 's/^.*= *//')

curl -sS "${BASE_URL:-http://localhost:8080}/v1/webhooks/custody/simulated" \
  -H "Content-Type: application/json" \
  -H "X-Timestamp: $timestamp" \
  -H "X-Signature: sha256=$signature" \
  --data-raw "$body"
echo
