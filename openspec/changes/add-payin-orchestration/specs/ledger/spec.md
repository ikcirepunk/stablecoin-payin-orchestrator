# Ledger de partida doble

## Purpose
Garantiza que el saldo de cada comercio se derive únicamente de asientos inmutables y balanceados.

## ADDED Requirements

### Requirement: Asiento balanceado
Todo asiento MUST tener al menos dos líneas con montos positivos, y la suma de débitos MUST ser igual a la de créditos. La regla se verifica en el dominio y en la base de datos al confirmar la transacción.

#### Scenario: Acreditación
- **WHEN** una orden pasa de CONFIRMED a SETTLED
- **THEN** se debita la cuenta de custodia del activo en su red
- **AND** se acredita la cuenta de saldo del comercio por el mismo monto

#### Scenario: Asiento descuadrado
- **WHEN** se intenta guardar un asiento cuyos débitos difieren de sus créditos
- **THEN** la base de datos rechaza la transacción completa

### Requirement: Inmutabilidad
Los asientos y sus líneas MUST NOT modificarse ni eliminarse. Una corrección es un asiento nuevo que referencia al original e invierte sus líneas.

#### Scenario: Intento de modificación
- **WHEN** se ejecuta UPDATE, DELETE o TRUNCATE sobre asientos o líneas
- **THEN** la base de datos lo rechaza

#### Scenario: Reverso único
- **WHEN** se intenta revertir dos veces el mismo asiento
- **THEN** el segundo reverso se rechaza

### Requirement: Escala por activo y red
Cada cuenta MUST pertenecer a una combinación de activo y red, porque el mismo activo puede tener distinta cantidad de decimales (USDC usa 6 en Ethereum y 7 en Stellar). Un asiento MUST NOT mezclar combinaciones.

#### Scenario: Asiento con redes mezcladas
- **WHEN** un asiento combina USDC en Ethereum con USDC en Stellar
- **THEN** se rechaza

### Requirement: Saldo derivado
El saldo MUST calcularse a partir de las líneas del ledger. No existe una columna de saldo.

#### Scenario: Consulta por activo
- **GIVEN** un comercio con pagos en USDC por dos redes
- **WHEN** consulta su saldo de USDC
- **THEN** recibe el saldo de cada red con sus decimales
- **AND** un total expresado en la mayor escala, sin perder precisión

#### Scenario: Saldo tras un reverso
- **GIVEN** un pago acreditado y luego revertido
- **THEN** su efecto neto en el saldo es cero
