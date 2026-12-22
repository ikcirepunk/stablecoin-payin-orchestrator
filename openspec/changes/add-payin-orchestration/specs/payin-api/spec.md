# API de pay-ins

## Purpose
Define el contrato REST para crear y consultar órdenes y saldos.

## ADDED Requirements

### Requirement: Formato común
Toda respuesta MUST tener code, message y data. El código 000 indica éxito, con el mensaje "Successful operation". Los campos usan snake_case y los montos son texto en unidades mínimas.

#### Scenario: Error de validación
- **WHEN** la petición tiene campos inválidos
- **THEN** se responde 400 con el código del diccionario y la lista de campos con su problema

#### Scenario: Monto numérico
- **WHEN** expected_amount llega como número JSON
- **THEN** se responde 400

### Requirement: Identificación del comercio
Toda operación del comercio MUST incluir X-Api-Key. Solo se almacena el hash de la clave.

#### Scenario: Clave ausente o desconocida
- **WHEN** la clave falta o no corresponde a un comercio activo
- **THEN** se responde 401

#### Scenario: Orden de otro comercio
- **WHEN** un comercio consulta una orden ajena
- **THEN** se responde 404, sin revelar que existe

### Requirement: Creación de orden
El sistema MUST validar presencia y formato de cada campo, y que el activo esté habilitado en la red.

#### Scenario: Orden válida
- **WHEN** la petición es correcta
- **THEN** se responde 201 con la orden, su dirección de depósito, decimales, confirmaciones requeridas y fechas

#### Scenario: Activo no disponible en la red
- **WHEN** se pide USDT en STELLAR
- **THEN** se responde 422

#### Scenario: Cuerpo demasiado grande
- **WHEN** el cuerpo supera 256 KB
- **THEN** se responde 413 sin interpretarlo

#### Scenario: El comercio se desconecta
- **WHEN** el comercio cierra la conexión mientras se registra la orden
- **THEN** la operación en curso termina, y repetir la petición con la misma clave devuelve la misma orden

### Requirement: Consulta de orden
La consulta MUST incluir las transacciones on-chain asociadas y el historial de estados en orden cronológico.

#### Scenario: Orden existente
- **WHEN** el comercio consulta una orden propia
- **THEN** recibe la orden, sus transacciones y su historial

### Requirement: Trazabilidad
Cada petición MUST tener un identificador de correlación, tomado de X-Correlation-Id si es válido o generado. Se devuelve en la respuesta y aparece en los logs, que nunca incluyen secretos ni datos personales.

#### Scenario: Identificador malicioso
- **WHEN** X-Correlation-Id contiene saltos de línea o supera la longitud permitida
- **THEN** se descarta y se genera otro
