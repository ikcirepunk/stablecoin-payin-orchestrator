#!/usr/bin/env bash
# Lee una transacción directamente en una red de prueba, sin pasar por custodia.
# Uso: scripts/onchain.sh [red] [tx_hash]
# Sin argumentos consulta una transferencia real de 0.5 USDC de prueba en Ethereum Sepolia.
set -euo pipefail
cd "$(dirname "$0")/.."

api_key=${PAYIN_DEMO_API_KEY:-$(sed -n 's/^PAYIN_DEMO_API_KEY=//p' .env | tr -d '\r')}
network=${1:-ETHEREUM_SEPOLIA}
tx_hash=${2:-0xe951837f5203f2fa18f236652bd6e87a8b716b5e0470a1f0f4694d391c1de422}

curl -sS "${BASE_URL:-http://localhost:8080}/v1/onchain/$network/transactions/$tx_hash" -H "X-Api-Key: $api_key"
echo
