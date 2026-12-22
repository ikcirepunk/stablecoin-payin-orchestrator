# Diseño

## Context
Servicio nuevo que mueve saldo a partir de eventos que no controla. La prioridad es la integridad; después, la latencia.

## Goals / Non-Goals
**Goals:** acreditar una sola vez, poder explicar cada saldo, y agregar redes o proveedores sin tocar el dominio.

**Non-Goals:** resolución manual de órdenes ON_HOLD, conciliación con el proveedor y conversión a fiat.

## Decisions

### Tres módulos Gradle
`domain`, `application` e `infrastructure`. Un paquete por capa habría sido más simple, pero permitiría importar Spring desde el dominio y descubrirlo tarde. Con módulos, ese código no compila.

### CQRS sobre una sola base
Los commands usan el agregado y JPA; las queries leen vistas con SQL directo. No hay base de lectura separada: agregaría retraso y otra fuente de verdad, sin un volumen que lo justifique.

### La orden es el límite de consistencia
`PayinOrder` contiene sus transferencias. Todos los eventos de una orden compiten por la misma versión optimista, y por eso las reglas de duplicados, reorgs y transferencias múltiples se resuelven en un solo lugar.

### Inbox en PostgreSQL
El webhook inserta y responde. Un worker toma eventos con `FOR UPDATE SKIP LOCKED`. Kafka o RabbitMQ agregarían una escritura doble (base y broker) que obligaría a tener un inbox de todos modos.

### Creación en dos transacciones
1. Reservar la clave de idempotencia y guardar la orden en CREATED.
2. Llamar a custodia sin transacción abierta, para no retener conexiones mientras responde.
3. Guardar la dirección y pasar a AWAITING_PAYMENT.

El identificador de la orden viaja a custodia como clave de idempotencia.

### Reglas críticas también en la base
El dominio valida primero. La base repite lo que no puede fallar: unicidad, asientos balanceados e inmutabilidad.

### Spring MVC con hilos virtuales
JPA bloquea el hilo. WebFlux obligaría a aislar cada acceso a datos sin mejorar el resultado.

## Finalidad por red

| Red | Confirmaciones | Motivo |
|---|---|---|
| ETHEREUM | 64 | Dos épocas, el tiempo normal hasta la finalidad |
| POLYGON | 128 | Valor conservador, por su historial de reorgs profundos |
| STELLAR | 1 | El consenso cierra cada ledger de forma definitiva |

Son valores iniciales; se cambian en la tabla `networks`.

## Risks / Trade-offs
- **Un proveedor comprometido puede firmar eventos falsos** → la lectura on-chain con web3j permitiría contrastarlos.
- **Reorg más profundo que el umbral** → asiento de reverso y ON_HOLD; el saldo puede quedar negativo si el comercio ya lo usó.
- **Los datos del pagador se comparten entre órdenes del mismo comercio** → una corrección de nombre o correo se refleja en órdenes anteriores.
- **Stellar no tiene log_index** → se usa el índice de la operación dentro de la transacción.
- **Si CONFIRMATIONS_UPDATED llega primero y su fecha es posterior al vencimiento**, un pago hecho a tiempo queda en ON_HOLD por LATE_PAYMENT → es el lado seguro: se revisa, no se pierde ni se acredita de más.
