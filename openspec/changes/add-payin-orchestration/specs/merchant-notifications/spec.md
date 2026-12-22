# Notificaciones al comercio

## Purpose
Informa al comercio cada cambio relevante de su orden, sin perder mensajes ni bloquear el procesamiento.

## ADDED Requirements

### Requirement: Outbox transaccional
Cada cambio de estado posterior a la creación MUST guardar su notificación en la misma transacción que el cambio.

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

#### Scenario: Entrega en desorden
- **WHEN** un aviso reintentado llega después de uno más reciente
- **THEN** su número de secuencia, creciente dentro de la orden, permite ignorarlo

#### Scenario: Secreto por comercio
- **WHEN** se firma una notificación
- **THEN** cada comercio verifica con un secreto propio, que no sirve para firmar avisos a otro

### Requirement: Destino seguro
El servicio MUST NOT enviar notificaciones a direcciones internas ni seguir redirecciones, porque el comercio elige la URL.

#### Scenario: URL hacia la red interna
- **WHEN** el dominio del webhook resuelve a una dirección privada o reservada
- **THEN** no se envía y se registra como intento fallido
