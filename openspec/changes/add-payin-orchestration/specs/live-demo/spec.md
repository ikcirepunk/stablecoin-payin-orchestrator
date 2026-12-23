# Demostración en vivo

## Purpose
Define una página que muestra el saldo de un comercio y sus movimientos mientras ocurren. Es una herramienta local, no parte del producto.

## ADDED Requirements

### Requirement: Saldo y movimientos en tiempo real
El sistema MUST enviar a la página el saldo del comercio de demostración junto con los últimos cambios de sus órdenes, sin que la página lo pida. El saldo y los movimientos MUST corresponder al mismo instante.

#### Scenario: Pago acreditado
- **WHEN** un pago alcanza las confirmaciones exigidas
- **THEN** la página recibe el movimiento SETTLED y el saldo que ya lo incluye

#### Scenario: Orden de otro comercio
- **WHEN** cambia una orden que no es del comercio de demostración
- **THEN** la página no la muestra

### Requirement: Llamadas reales
Cada pago enviado desde la página, a mano o de forma automática, MUST pasar por los endpoints públicos, con su autenticación o su firma. La página MUST recibir la respuesta real.

#### Scenario: Evento con firma falsa
- **WHEN** se envía un evento firmado con otro secreto
- **THEN** la página recibe el 401 del webhook y el saldo no cambia

#### Scenario: Evento repetido
- **WHEN** el mismo evento llega dos veces
- **THEN** la página recibe la marca de duplicado y el saldo no cambia

### Requirement: Solo en el perfil local
La página MUST NOT existir fuera del perfil local, y las claves MUST NOT llegar al navegador.

#### Scenario: Otro perfil
- **WHEN** el servicio arranca sin el perfil local
- **THEN** la ruta de la página responde 404
