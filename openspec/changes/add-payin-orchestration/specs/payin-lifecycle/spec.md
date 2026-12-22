# Ciclo de vida del pay-in

## Purpose
Define los estados de una orden de pay-in, las transiciones permitidas y cómo se evalúa cada transferencia recibida en la dirección de depósito.

## ADDED Requirements

### Requirement: Transiciones explícitas
El sistema MUST permitir únicamente estas transiciones y rechazar cualquier otra con un error de transición inválida, sin modificar la orden:

| Desde | Hacia |
|---|---|
| CREATED | AWAITING_PAYMENT, FAILED |
| AWAITING_PAYMENT | DETECTED, EXPIRED, ON_HOLD, FAILED |
| DETECTED | CONFIRMED, AWAITING_PAYMENT, ON_HOLD, FAILED |
| CONFIRMED | SETTLED, AWAITING_PAYMENT, ON_HOLD, FAILED |
| SETTLED | ON_HOLD |
| EXPIRED | ON_HOLD |
| ON_HOLD | AWAITING_PAYMENT |
| FAILED | ninguno |

#### Scenario: Transición inválida
- **GIVEN** una orden en CREATED
- **WHEN** se intenta marcarla como SETTLED
- **THEN** la operación se rechaza
- **AND** la orden conserva su estado y su historial

#### Scenario: Historial completo
- **WHEN** una orden cambia de estado
- **THEN** se registra el estado anterior, el nuevo, el motivo, el tx_hash si aplica y la fecha

### Requirement: Dirección de depósito
La orden MUST almacenarse en CREATED antes de solicitar la dirección al proveedor, y MUST pasar a AWAITING_PAYMENT al asignarla.

#### Scenario: Proveedor no disponible
- **WHEN** el proveedor falla de forma temporal
- **THEN** la orden permanece en CREATED sin dirección
- **AND** un reintento posterior completa la asignación

#### Scenario: Proveedor rechaza la solicitud
- **WHEN** el proveedor responde con un error no recuperable
- **THEN** la orden pasa a FAILED

#### Scenario: Vencimiento sin dirección
- **WHEN** una orden en CREATED supera su fecha de expiración
- **THEN** pasa a FAILED, porque nunca pudo recibir un pago

### Requirement: Confirmaciones por red
La orden MUST pasar a CONFIRMED solo cuando la transferencia alcanza las confirmaciones exigidas por la red. El umbral se copia en la orden al crearla, para que un cambio de configuración no altere órdenes en curso.

#### Scenario: Confirmaciones insuficientes
- **GIVEN** una red que exige 64 confirmaciones
- **WHEN** llega una transferencia válida con 3
- **THEN** la orden queda en DETECTED

#### Scenario: Umbral alcanzado en el primer evento
- **WHEN** el primer evento recibido ya cumple el umbral
- **THEN** la orden recorre DETECTED y CONFIRMED, y ambos quedan en el historial

### Requirement: Diferencia de monto
Una transferencia menor o mayor al monto esperado MUST llevar la orden a ON_HOLD con motivo UNDERPAID u OVERPAID. No existe tolerancia.

#### Scenario: Pago insuficiente
- **WHEN** llega una transferencia por una unidad mínima menos
- **THEN** la orden pasa a ON_HOLD con motivo UNDERPAID
- **AND** no se registra ningún asiento

#### Scenario: Pago en exceso
- **WHEN** llega una transferencia por una unidad mínima más
- **THEN** la orden pasa a ON_HOLD con motivo OVERPAID

### Requirement: Expiración y pago tardío
Una orden en AWAITING_PAYMENT MUST pasar a EXPIRED al vencer. Un pago cuya fecha on-chain sea igual o posterior al vencimiento, o que llegue con la orden ya EXPIRED, MUST pasar a ON_HOLD con motivo LATE_PAYMENT.

#### Scenario: Pago sobre orden expirada
- **GIVEN** una orden en EXPIRED
- **WHEN** llega una transferencia por el monto exacto
- **THEN** la orden pasa a ON_HOLD con motivo LATE_PAYMENT

#### Scenario: Pago a tiempo aún en camino
- **GIVEN** una orden vencida hace menos que el margen configurado
- **WHEN** llega un pago con fecha anterior al vencimiento
- **THEN** la orden aún no expiró y el pago se acepta

#### Scenario: Expiración con pago en curso
- **GIVEN** una orden en DETECTED
- **WHEN** se cumple su fecha de expiración
- **THEN** la orden no expira, porque el pago ya fue observado a tiempo

### Requirement: Reorganización de red
Ante TRANSFER_REORGED sobre la transferencia asociada, la orden MUST volver a AWAITING_PAYMENT si no fue acreditada. Si ya fue acreditada, MUST registrarse el asiento de reverso y pasar a ON_HOLD con motivo REORG_AFTER_SETTLEMENT, en la misma transacción.

#### Scenario: Reorg antes de acreditar
- **GIVEN** una orden en DETECTED o CONFIRMED
- **WHEN** su transferencia es revertida
- **THEN** la orden vuelve a AWAITING_PAYMENT y puede recibir otra transferencia

#### Scenario: Reorg de un pago en cuarentena no acreditado
- **GIVEN** una orden en ON_HOLD por UNDERPAID
- **WHEN** su transferencia es revertida
- **THEN** la orden vuelve a AWAITING_PAYMENT, y expira después si ya venció

#### Scenario: Reorg después de acreditar
- **GIVEN** una orden en SETTLED
- **WHEN** su transferencia es revertida
- **THEN** existe un asiento de reverso por el mismo monto
- **AND** la orden queda en ON_HOLD y solo una revisión manual puede resolverla

#### Scenario: Evento anterior al reorg que llega después
- **GIVEN** una transferencia marcada como revertida
- **WHEN** llega un evento de esa transferencia con fecha igual o anterior al reorg
- **THEN** el evento se ignora

#### Scenario: Transacción incluida de nuevo
- **GIVEN** una transferencia revertida antes de acreditarse
- **WHEN** llega un evento posterior al reorg con el mismo tx_hash y log_index
- **THEN** la transferencia se evalúa otra vez como un pago nuevo

### Requirement: Múltiples transferencias a la misma dirección
El sistema MUST NOT sumar transferencias de forma automática. Cada una se registra por separado y solo una puede ser el pago de la orden.

#### Scenario: Segunda transferencia antes de acreditar
- **GIVEN** una orden en DETECTED o CONFIRMED
- **WHEN** llega una transferencia distinta a la misma dirección
- **THEN** la orden pasa a ON_HOLD con motivo MULTIPLE_TRANSFERS

#### Scenario: Segunda transferencia después de acreditar
- **GIVEN** una orden en SETTLED
- **WHEN** llega una transferencia distinta
- **THEN** la orden sigue en SETTLED, porque su pago es válido
- **AND** la transferencia queda registrada sin asignar, para revisión

#### Scenario: Transferencia adicional en cuarentena
- **GIVEN** una orden en ON_HOLD
- **WHEN** llega otra transferencia
- **THEN** se registra sin asignar y el motivo original no cambia

#### Scenario: Reorg con otra transferencia vigente
- **GIVEN** una orden en ON_HOLD por MULTIPLE_TRANSFERS
- **WHEN** una de las transferencias es revertida y otra sigue vigente
- **THEN** la orden permanece en ON_HOLD, porque el sistema no elige un pago por su cuenta
- **AND** vuelve a AWAITING_PAYMENT solo si todas son revertidas
