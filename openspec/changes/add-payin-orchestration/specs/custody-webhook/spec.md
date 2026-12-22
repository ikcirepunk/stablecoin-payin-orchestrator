# Webhook del proveedor de custodia

## Purpose
Define el contrato de los eventos on-chain que envía el proveedor de custodia y cómo se reciben de forma segura.

## ADDED Requirements

### Requirement: Contrato del evento
El evento MUST incluir: event_id, event_type (TRANSFER_DETECTED, CONFIRMATIONS_UPDATED o TRANSFER_REORGED), network, tx_hash, log_index, from_address, to_address, asset (código o contrato del token), amount (texto en unidades mínimas), block_number, confirmations y occurred_at.

#### Scenario: Evento incompleto
- **WHEN** falta un campo obligatorio o su formato es inválido
- **THEN** se responde 400 y el evento no se procesa

### Requirement: Autenticidad
El sistema MUST validar una firma HMAC-SHA256 calculada sobre la marca de tiempo y el cuerpo exacto recibido, con comparación en tiempo constante, antes de interpretar el JSON. El secreto se obtiene de configuración externa.

#### Scenario: Firma inválida o ausente
- **WHEN** la firma no coincide
- **THEN** se responde 401 y no se guarda el evento

#### Scenario: Repetición antigua
- **WHEN** la marca de tiempo firmada está fuera de la ventana permitida
- **THEN** se responde 401

### Requirement: Recepción desacoplada
El endpoint MUST guardar el evento en un inbox y responder 202 sin esperar su procesamiento. Los eventos se reparten por una cola de mensajes, que no es fuente de verdad.

#### Scenario: Caída durante el procesamiento
- **WHEN** el servicio se detiene después de responder 202
- **THEN** el evento sigue pendiente y se procesa al reiniciar

#### Scenario: Cola no disponible
- **WHEN** la cola de mensajes no responde
- **THEN** el endpoint sigue respondiendo 202
- **AND** los eventos se procesan cuando la cola vuelve

#### Scenario: Mensaje perdido
- **WHEN** un evento publicado no se procesa dentro del tiempo de su reserva
- **THEN** se publica de nuevo

#### Scenario: Mensaje repetido
- **WHEN** la cola entrega dos veces el mismo evento
- **THEN** sus efectos se aplican una sola vez

#### Scenario: Evento que falla de forma repetida
- **WHEN** un evento agota sus reintentos
- **THEN** queda marcado como fallido, con el error y su contenido original, sin bloquear a los demás

### Requirement: Tolerancia al desorden
Los eventos MUST aplicarse sin depender del orden de llegada.

#### Scenario: Confirmaciones antes de la detección
- **WHEN** CONFIRMATIONS_UPDATED llega antes que TRANSFER_DETECTED
- **THEN** la transferencia se registra con los datos del primero
- **AND** el TRANSFER_DETECTED posterior no reduce las confirmaciones

#### Scenario: Reorg antes de la detección
- **WHEN** TRANSFER_REORGED llega antes que TRANSFER_DETECTED
- **THEN** la transferencia queda registrada como revertida y la detección anterior al reorg se ignora

### Requirement: Correspondencia con la orden
La transferencia MUST asociarse por red y dirección de destino, y su activo MUST coincidir con el de la orden.

#### Scenario: Dirección desconocida
- **WHEN** la dirección de destino no pertenece a ninguna orden
- **THEN** el evento queda como no conciliado y no cambia ninguna orden

#### Scenario: Token falso
- **WHEN** el contrato del token no coincide con el registrado para el activo
- **THEN** el evento queda como no conciliado y no cambia la orden

### Requirement: Proveedores intercambiables
El dominio MUST depender solo del puerto CustodyProvider. El proveedor de cada red se elige por configuración.

#### Scenario: Red nueva
- **WHEN** se agrega una red con otro proveedor
- **THEN** no se modifica el dominio

#### Scenario: Solicitud repetida de dirección
- **WHEN** se pide dos veces la dirección de la misma orden
- **THEN** el proveedor devuelve la misma dirección
