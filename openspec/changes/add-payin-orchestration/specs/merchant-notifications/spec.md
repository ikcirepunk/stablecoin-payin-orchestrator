# Notificaciones al comercio

## Purpose
Informa al comercio cada cambio relevante de su orden, sin perder mensajes ni bloquear el procesamiento.

## ADDED Requirements

### Requirement: Outbox transaccional
Cada cambio de estado relevante MUST guardar su notificación en la misma transacción que el cambio.

#### Scenario: Transacción revertida
- **WHEN** falla la transacción que cambia el estado
- **THEN** no existe la notificación

### Requirement: Entrega con reintentos
El sistema MUST reintentar con espera exponencial y variación aleatoria hasta un máximo configurable. La entrega es al menos una vez.

#### Scenario: Comercio no disponible
- **WHEN** el webhook del comercio falla o no responde a tiempo
- **THEN** se programa otro intento y se registra el error

#### Scenario: Intentos agotados
- **WHEN** se alcanza el máximo de intentos
- **THEN** la notificación queda como fallida y disponible para reenvío manual

### Requirement: Mensaje verificable
Cada notificación MUST incluir un identificador estable y una firma HMAC-SHA256 en un encabezado.

#### Scenario: Entrega repetida
- **WHEN** la misma notificación se entrega dos veces
- **THEN** ambas llevan el mismo identificador, para que el comercio descarte la repetida
