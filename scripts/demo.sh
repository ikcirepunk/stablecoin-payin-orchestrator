#!/usr/bin/env bash
# Recorre el servicio completo: crear, detectar, confirmar, acreditar, duplicar y revertir por un reorg.
set -euo pipefail
cd "$(dirname "$0")/.."

export BASE_URL=${BASE_URL:-http://localhost:8080}
api_key=${PAYIN_DEMO_API_KEY:-$(sed -n 's/^PAYIN_DEMO_API_KEY=//p' .env | tr -d '\r')}
run=$(openssl rand -hex 4)

field() { sed -n "s/.*\"$1\":\"\([^\"]*\)\".*/\1/p" | head -1; }
get() { curl -sS "$BASE_URL$1" -H "X-Api-Key: $api_key"; }
step() { printf '\n== %s\n' "$1"; }

# El procesamiento es asíncrono: el webhook responde antes de aplicar el evento.
wait_for() {
  local status=
  for _ in $(seq 1 40); do
    status=$(get "/v1/payins/$payin_id" | sed 's/"transactions".*//' | field status)
    [ "$status" = "$1" ] && { echo "Estado: $status"; return; }
    sleep 0.25
  done
  echo "Se esperaba $1 y la orden está en ${status:-desconocido}" >&2
  exit 1
}

step "Crear una orden por 1 USDC"
created=$(curl -sS "$BASE_URL/v1/payins" \
  -H "X-Api-Key: $api_key" -H "Idempotency-Key: demo-$run" -H "Content-Type: application/json" \
  -d "{\"merchant_order_id\":\"ORDER-$run\",\"expected_amount\":\"1000000\",\"asset\":\"USDC\",\"network\":\"ETHEREUM\",
       \"country\":\"CO\",\"webhook_url\":\"https://merchant.example/webhooks/payins\",
       \"payer\":{\"document_type\":\"CC\",\"document_number\":\"1000000001\",\"full_name\":\"Ada Prueba\",\"email\":\"ada@example.com\"}}")
echo "$created"
payin_id=$(echo "$created" | field payin_id)
address=$(echo "$created" | field deposit_address)
: "${payin_id:?no se creó la orden}" "${address:?la orden no tiene dirección}"
tx_hash=0x$(openssl rand -hex 32)

step "Custodia detecta el pago"
scripts/custody-event.sh TRANSFER_DETECTED "$address" 1 1000000 "$tx_hash"
wait_for DETECTED

step "Llegan las 64 confirmaciones, dos veces el mismo evento"
scripts/custody-event.sh CONFIRMATIONS_UPDATED "$address" 64 1000000 "$tx_hash" "evt-$run"
scripts/custody-event.sh CONFIRMATIONS_UPDATED "$address" 64 1000000 "$tx_hash" "evt-$run"
wait_for SETTLED

step "Saldo del comercio"
get /v1/balances/USDC; echo

step "Un reorg elimina la transacción ya acreditada"
scripts/custody-event.sh TRANSFER_REORGED "$address" 0 1000000 "$tx_hash"
wait_for ON_HOLD

step "Saldo después del asiento de reverso"
get /v1/balances/USDC; echo

step "Orden con sus transacciones e historial"
get "/v1/payins/$payin_id"; echo
