# Orquestación de pay-ins en stablecoins

## Why
Un comercio necesita cobrar en USDC o USDT y recibir el saldo solo cuando el pago es irreversible. Las redes blockchain entregan eventos repetidos, desordenados y a veces revertidos, así que acreditar sin control produce dinero duplicado o inexistente.

## What Changes
- Alta y consulta de órdenes de pay-in con idempotencia.
- Asignación de una dirección de depósito por orden, mediante un proveedor de custodia intercambiable.
- Recepción de eventos on-chain firmados, con procesamiento desacoplado.
- Máquina de estados explícita con confirmaciones por red, reorgs, expiración y cuarentena.
- Ledger de partida doble inmutable como única fuente del saldo.
- Notificaciones firmadas al comercio mediante outbox.

## Capabilities

### New Capabilities
- `payin-lifecycle`: estados, transiciones y reglas de pago.
- `ledger`: asientos, reversos y saldo.
- `idempotency`: creación, eventos y acreditación sin duplicados.
- `custody-webhook`: contrato con el proveedor de custodia.
- `merchant-notifications`: outbox, reintentos y firma.
- `payin-api`: contrato REST, validación y errores.

## Impact
Servicio nuevo. Requiere PostgreSQL. Quedan fuera la autenticación de usuarios finales, las llaves privadas, la conversión a fiat, los payouts y las interfaces gráficas.
