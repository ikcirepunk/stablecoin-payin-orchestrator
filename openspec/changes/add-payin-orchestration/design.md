# Diseño

## Context
Servicio nuevo que mueve saldo a partir de eventos que no controla. La prioridad es la integridad; después, la latencia.

## Goals / Non-Goals
**Goals:** acreditar una sola vez, poder explicar cada saldo, y agregar redes o proveedores sin tocar el dominio.

**Non-Goals:** resolución manual de órdenes ON_HOLD, conciliación con el proveedor y conversión a fiat.

## Decisions

### Tres módulos Gradle
`domain`, `application` e `infrastructure`. Un paquete por capa habría sido más simple, pero permitiría importar Spring desde el dominio y descubrirlo tarde. Con módulos, ese código no compila.

### Lombok solo en infraestructura
Genera constructores, getters y loggers al compilar, y no viaja en el jar. El dominio y la aplicación siguen en Java puro, con `record` para los datos. `@Data` se descartó: agrega setters, compara entidades JPA por todos sus campos y su `toString` podría llevar datos del pagador a los logs. `lombok.config` hace fallar la compilación si alguien lo usa.

### CQRS sobre una sola base
Los commands usan el agregado y JPA; las queries leen vistas con SQL directo. No hay base de lectura separada: agregaría retraso y otra fuente de verdad, sin un volumen que lo justifique.

### La orden es el límite de consistencia
`PayinOrder` contiene sus transferencias. Todos los eventos de una orden compiten por la misma versión optimista, y por eso las reglas de duplicados, reorgs y transferencias múltiples se resuelven en un solo lugar.

### Inbox en PostgreSQL, reparto con RabbitMQ
El webhook guarda el evento en el inbox y responde. Un worker reserva los pendientes, publica su identificador en RabbitMQ y varios consumidores los procesan.

Publicar desde el webhook sería una escritura doble: si la base confirma y el broker falla, el pago se pierde. Por eso la verdad está en el inbox y la cola solo reparte el trabajo:
- **Mensaje perdido o broker caído:** la reserva vence en 60 segundos y el evento se publica otra vez.
- **Mensaje repetido:** el consumidor solo toma eventos pendientes; el segundo no encuentra nada que hacer.
- **Procesamiento fallido:** el mensaje se descarta y el inbox decide cuándo reintentar, así que no hace falta una cola de mensajes muertos.
- **Datos personales:** no salen de la base, porque el mensaje solo lleva un identificador.

El mensaje vence junto con su reserva, para que las repeticiones no se acumulen. El costo es un componente más que operar y hasta medio segundo de espera antes de publicar. RabbitMQ y no Kafka, porque se reparten tareas: no hace falta conservar ni releer un historial, que ya está en el inbox.

### Creación en dos transacciones
1. Reservar la clave de idempotencia y guardar la orden en CREATED.
2. Llamar a custodia sin transacción abierta, para no retener conexiones mientras responde.
3. Guardar la dirección y pasar a AWAITING_PAYMENT.

El identificador de la orden viaja a custodia como clave de idempotencia.

### Acreditar en la misma transacción que confirma
El evento que completa las confirmaciones cambia la orden, escribe el asiento, guarda el aviso y se marca como procesado en una sola transacción. Separar la confirmación de la acreditación dejaría órdenes en CONFIRMED sin saldo si el proceso muere en medio. Si dos eventos de la orden coinciden, pierde el que guarda después: se revierte completo y se procesa de nuevo.

### El repositorio escribe el outbox
El aviso se crea donde se guarda el historial. Hacerlo en cada caso de uso permitiría olvidar uno; el costo es que esa regla vive en infrastructure.

### Entrega de avisos con reserva
Un worker reserva el aviso, lo envía sin transacción abierta y registra el resultado. Si muere, otro lo toma al vencer la reserva. Por eso la entrega es al menos una vez, con un identificador estable para descartar repetidos.

### Secreto por comercio derivado
El secreto de firma de cada comercio es un HMAC de su identificador con un secreto maestro. Evita guardar secretos en la base; a cambio, rotar el maestro cambia el de todos.

### Resiliencia ante custodia
Tres intentos con espera exponencial y un circuit breaker por proveedor. Reintentar es seguro porque la orden viaja como clave de idempotencia. Un adaptador real debe definir además sus propios límites de tiempo.

### Lectura on-chain separada de la acreditación
Un adaptador con web3j consulta el recibo de una transacción y sus confirmaciones en Sepolia o Amoy. Es una query con su propio puerto: no firma, no envía y no cambia órdenes. Si el nodo falla, los pagos siguen.

No decide acreditaciones porque la custodia es simulada: sus transacciones no existen en ninguna red. Con un proveedor real, el paso siguiente es comparar cada pago con la red antes de acreditarlo, fuera de la transacción de base de datos.

### Reglas críticas también en la base
El dominio valida primero. La base repite lo que no puede fallar: unicidad, asientos balanceados e inmutabilidad.

### WebFlux funcional en los bordes, JPA y JDBC adentro
Las rutas, los workers y el envío de avisos se escriben como flujos declarativos: `ApiRoutes` es el índice del API y cada handler se lee de arriba hacia abajo. Los casos de uso siguen siendo Java sin Reactor, y cada uno corre completo en un hilo, igual que su transacción.

JPA y JDBC bloquean, así que un único punto (`Blocking`) los lleva a hilos propios. BlockHound hace fallar las pruebas si algo bloquea el event loop. Un caso de uso que ya empezó no se interrumpe si el cliente se desconecta: cortarlo rompería la transacción y su conexión.

El costo es que la base sigue siendo el límite de rendimiento: WebFlux evita retener hilos durante la red, no acelera las consultas. R2DBC lo resolvería, pero obligaría a dejar JPA, que es un requisito, y a llevar Reactor hasta los casos de uso.

### Demostración en vivo aislada
Una página local muestra el saldo y los movimientos mientras ocurren. Sus botones llaman por HTTP a los endpoints públicos, así que recorren la misma autenticación y firma que un cliente real. Los cambios llegan por SSE: el servidor consulta la base cada 250 ms y envía solo lo que cambió. Un bus en memoria sería más inmediato, pero no vería lo que hace otra instancia y obligaría a tocar los casos de uso. Todo vive en el paquete `demo`, solo con el perfil `local`, y ningún otro paquete puede depender de él.

## Finalidad por red

| Red | Confirmaciones | Motivo |
|---|---|---|
| ETHEREUM | 64 | Dos épocas, el tiempo normal hasta la finalidad |
| POLYGON | 128 | Valor conservador, por su historial de reorgs profundos |
| STELLAR | 1 | El consenso cierra cada ledger de forma definitiva |

Son valores iniciales; se cambian en la tabla `networks`.

## Risks / Trade-offs
- **Un proveedor comprometido puede firmar eventos falsos** → la lectura on-chain ya permite contrastarlos a mano; falta hacerlo antes de cada acreditación.
- **Reorg más profundo que el umbral** → asiento de reverso y ON_HOLD; el saldo puede quedar negativo si el comercio ya lo usó.
- **Los datos del pagador se comparten entre órdenes del mismo comercio** → una corrección de nombre o correo se refleja en órdenes anteriores.
- **RabbitMQ caído más de dos minutos** (el margen de expiración) → una orden pagada a tiempo puede expirar antes de procesar su evento; el pago no se pierde, pero queda en ON_HOLD para revisión.
- **Stellar no tiene log_index** → se usa el índice de la operación dentro de la transacción.
- **Si CONFIRMATIONS_UPDATED llega primero y su fecha es posterior al vencimiento**, un pago hecho a tiempo queda en ON_HOLD por LATE_PAYMENT → es el lado seguro: se revisa, no se pierde ni se acredita de más.
