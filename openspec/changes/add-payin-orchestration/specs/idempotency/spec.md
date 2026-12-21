# Idempotencia y concurrencia

## Purpose
Asegura que repetir una petición o un evento, incluso al mismo tiempo, produzca un solo efecto.

## ADDED Requirements

### Requirement: Creación idempotente
La creación MUST exigir el encabezado Idempotency-Key, con alcance por comercio.

#### Scenario: Repetición exacta
- **WHEN** se repite la petición con la misma clave y el mismo contenido
- **THEN** se responde 200 con la orden original y no se crea otra

#### Scenario: Clave reutilizada con otro contenido
- **WHEN** la misma clave llega con un contenido distinto
- **THEN** se responde 422 y no se crea ninguna orden

#### Scenario: Orden del comercio repetida
- **WHEN** llega otra clave con un identificador de orden del comercio ya usado
- **THEN** se responde 409

#### Scenario: Peticiones simultáneas
- **WHEN** llegan varias peticiones idénticas al mismo tiempo
- **THEN** existe una sola orden y todas las respuestas la identifican

### Requirement: Eventos idempotentes
Un evento MUST identificarse por proveedor e identificador del evento. Una transferencia MUST identificarse por red, tx_hash y log_index.

#### Scenario: Evento duplicado
- **WHEN** el proveedor envía dos veces el mismo evento
- **THEN** ambas entregas reciben respuesta exitosa y solo la primera produce efectos

#### Scenario: Misma transferencia con distinto evento
- **WHEN** dos eventos con identificadores distintos describen la misma transferencia
- **THEN** la transferencia se registra una sola vez

### Requirement: Acreditación única
Un pago MUST acreditarse como máximo una vez. Lo garantizan la versión optimista de la orden y una restricción única sobre el asiento de acreditación.

#### Scenario: Confirmaciones concurrentes
- **WHEN** varios procesos aplican a la vez el evento que confirma el pago
- **THEN** existe un solo asiento de acreditación
- **AND** los procesos perdedores reintentan y no producen efectos
