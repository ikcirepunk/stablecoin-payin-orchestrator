# Lectura on-chain

## Purpose
Define la consulta directa de una transacción en una red de prueba, independiente del proveedor de custodia.

## ADDED Requirements

### Requirement: Consulta de una transacción
El sistema MUST leer el recibo de una transacción en un nodo de la red y devolver su resultado, su bloque, sus confirmaciones y sus transferencias ERC-20. El bloque que la incluye cuenta como una confirmación.

#### Scenario: Transferencia incluida en un bloque
- **WHEN** se consulta una transacción con un evento Transfer
- **THEN** se devuelven el contrato, el origen, el destino y el monto en unidades mínimas

#### Scenario: Transacción rechazada por el contrato
- **WHEN** la transacción está en un bloque pero falló
- **THEN** se informa como REVERTED

#### Scenario: Evento de otro tipo
- **WHEN** el recibo contiene transferencias de NFT u otros eventos
- **THEN** no aparecen como transferencias ERC-20

#### Scenario: Transacción desconocida o pendiente
- **WHEN** la transacción no está en un bloque
- **THEN** se responde 404

### Requirement: Solo lectura
La consulta MUST NOT cambiar órdenes ni saldos, firmar ni enviar transacciones.

#### Scenario: Red sin nodo configurado
- **WHEN** se consulta una red que no tiene nodo
- **THEN** se responde 404 sin llamar a ninguna red

#### Scenario: Nodo caído
- **WHEN** el nodo no responde a tiempo o devuelve un error
- **THEN** se responde 503 y el procesamiento de pagos no se afecta
