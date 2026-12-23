# Bitácora de uso de IA

Agente: Claude Code. Instrucciones persistentes: [CLAUDE.md](../CLAUDE.md).

Cada entrada separa lo que generó el agente, lo que se corrigió y cómo se validó. No se entregaron al agente secretos ni datos reales.

## 2026-12-21 · Especificación y arquitectura

**Decisiones de Erick:** Java con tres capas (domain, application, infrastructure), CQRS con `command` y `query` separados, tres módulos Gradle, inbox en PostgreSQL y alcance de la primera entrega. Aprobó el plan antes de escribir código.

**Generó el agente:** la especificación OpenSpec, el contrato OpenAPI, los tres módulos, el dominio, las migraciones, la creación y consulta de órdenes, y las pruebas.

**Errores del agente detectados y corregidos durante el trabajo:**

| Error | Cómo se detectó | Corrección |
|---|---|---|
| Con dos transferencias revertidas una tras otra, la orden quedaba atascada en ON_HOLD | Relectura del agregado | La orden vuelve a AWAITING_PAYMENT cuando no queda ninguna transferencia vigente; se agregó el escenario a la especificación y una prueba |
| Guardar una orden con una transferencia nueva fallaba, porque `saveAndFlush` hace `merge` sobre una entidad ya administrada | Prueba de persistencia con PostgreSQL | Se usa `flush` sobre el contexto actual |

**Correcciones de Erick:** Ninguna sobre el código en esta etapa. Definí la arquitectura de tres capas con CQRS y aprobé el plan.

**Validación:**
- `./gradlew build`: pruebas unitarias, de arquitectura y de integración con PostgreSQL real.
- OpenSpec CLI en modo estricto.
- Un import de Spring en `domain` no compila (probado en una copia temporal).
- Arranque siguiendo el README, con creación, repetición, conflicto y consulta por `curl`. Los logs no contienen datos personales ni la API key.

## 2026-12-22 · Eventos, acreditación, saldo, notificaciones y entrega

**Decisión de Erick:** el orden de trabajo: webhook y procesamiento, acreditación, expiración y saldo, notificaciones y, al final, documentos y Docker.

**Generó el agente:** el webhook con HMAC y su inbox, el procesamiento con acreditación y reverso, la expiración, el saldo, el outbox, la resiliencia ante custodia, Docker, el flujo de CI, los scripts y las pruebas.

**Errores del agente detectados y corregidos durante el trabajo:**

| Error | Cómo se detectó | Corrección |
|---|---|---|
| Pruebas inestables: programaban reintentos con el reloj de PostgreSQL y el servicio usa el de la aplicación | Una corrida falló al medir tiempos; se reprodujo con dos suites a la vez | Las pruebas ya no dependen de que ambos relojes coincidan; seis corridas bajo la misma carga, sin fallos |
| Una coma sin comillas dejaba inválido un esquema del contrato OpenAPI | Validador de OpenAPI | Se corrigió y la validación quedó en CI |
| Constantes `double` en la configuración del reintento | Regla de ArchUnit | Se usan los valores predeterminados de la librería |
| El dominio tenía 83 % de líneas cubiertas, sin pruebas de una transacción que cambia de bloque | Umbral de cobertura nuevo | Se agregaron pruebas de ese caso y de las invariantes; el umbral no se bajó |
| La imagen base tenía vulnerabilidades con corrección publicada | Trivy | La imagen aplica las actualizaciones de seguridad al construirse |

**Correcciones de Erick:** Pedí agrupar los módulos dentro de `src/`, porque la raíz se veía desordenada.

**Validación:**
- `./gradlew build`, incluidas las pruebas de concurrencia de creación, acreditación, expiración y entrega de avisos.
- OpenSpec CLI en modo estricto y validador de OpenAPI.
- `docker compose up` y `scripts/demo.sh` de principio a fin. Los logs no contienen datos personales ni secretos.
- gitleaks sobre todo el historial y Trivy sobre la imagen.

## 2026-12-22 · Migración a WebFlux funcional

**Decisión de Erick:** usar WebFlux con un estilo funcional y declarativo, fácil de leer, en lugar de Spring MVC con hilos virtuales, que era la propuesta del agente.

**Generó el agente:** las rutas funcionales, los handlers, los workers como flujos, el cliente de avisos con `WebClient`, el aislamiento de JPA y JDBC, y el paso de las pruebas a un servidor real con BlockHound.

**Errores del agente detectados y corregidos durante el trabajo:**

| Error | Cómo se detectó | Corrección |
|---|---|---|
| El validador leía archivos del classpath en el event loop en cada petición, porque con JPA presente consulta si cada atributo es perezoso | BlockHound: 62 pruebas con error 500 | El validador ya no consulta a JPA, porque solo valida peticiones |
| Los textos de validación se leían del disco en el primer rechazo, en el idioma de la máquina | BlockHound: 7 pruebas | Textos en inglés, cargados al arrancar; una prueba lo comprueba en una máquina en español |
| Generar el identificador de correlación leía `/dev/urandom` en el event loop; en Windows no ocurre y el agente solo había probado allí | El CI falló después de subir a `main`; se reprodujo en un contenedor Linux | Generador que toma la semilla una sola vez, al arrancar |
| Si el cliente se desconectaba, se interrumpía el hilo en plena transacción | Relectura del código; se demostró con una prueba que falló tres de tres veces | Un caso de uso que empezó siempre termina |

**Validación:**
- `./gradlew build`: 278 pruebas, sin fallos. La suite de infraestructura se repitió mientras se construía la imagen.
- En Docker, 80 peticiones de creación cortadas a mitad de camino: al repetirlas, todas las que habían empezado devolvieron la misma orden, sin conexiones rotas.
- `docker compose up` y `scripts/demo.sh` de principio a fin. Los logs no contienen datos personales ni secretos.
- OpenSpec CLI en modo estricto y validador de OpenAPI.

## 2026-12-22 · Eventos con RabbitMQ

**Decisión de Erick:** procesar los eventos del proveedor con RabbitMQ, como servicio adicional en `docker-compose.yml`. El agente había recomendado no agregar un broker.

**Generó el agente:** la reserva y publicación de eventos pendientes, el consumidor, el servicio de Docker y las pruebas con RabbitMQ real. Se mantuvo el inbox para no escribir en dos sistemas a la vez.

**Validación:**
- `./gradlew build`: 282 pruebas, sin fallos, en Windows y en un contenedor Linux.
- `docker compose up` y `scripts/demo.sh` de principio a fin.
- Con RabbitMQ apagado, 20 pagos recibidos con 202 y acreditados al volver. Con el servicio detenido a la fuerza tras recibir otros 20, todos acreditados al reiniciar. En total, 40 pagos y 40 asientos.
- Los logs no contienen datos personales ni secretos.

## 2026-12-22 · Lectura on-chain con web3j

**Decisión de Erick:** implementar también el último punto opcional de la prueba.

**Generó el agente:** el adaptador con web3j, la consulta `GET /v1/onchain/{network}/transactions/{tx_hash}`, su especificación, el script de ejemplo y las pruebas. Propuso dejarla como consulta, sin participar en la acreditación, porque las transacciones de la custodia simulada no existen en ninguna red.

**Validación:**
- `./gradlew build`: 294 pruebas, sin fallos, en Windows y en un contenedor Linux. Usan un nodo local que responde con el recibo de una transferencia real de Sepolia.
- Con el servicio en Docker se leyeron transferencias reales de Ethereum Sepolia y Polygon Amoy.
- OpenSpec en modo estricto, validador de OpenAPI y Trivy sobre la imagen, sin hallazgos.
- Los logs no contienen secretos, datos personales ni la dirección del nodo.

## 2026-12-22 · Lombok en infraestructura

**Decisión de Erick:** usar Lombok para quitar código repetitivo. El agente propuso limitarlo a `infrastructure` y bloquear `@Data` y `@Setter`, porque los setters saltarían la máquina de estados.

**Generó el agente:** la configuración, el cambio en 32 clases y la comprobación de que `@Data` no compila. Cada constructor se reemplazó solo si el orden de sus parámetros coincidía con el de los campos.

**Errores del agente detectados y corregidos durante el trabajo:**

| Error | Cómo se detectó | Corrección |
|---|---|---|
| El primer aviso a un comercio podía hacer la consulta DNS en el event loop. Venía de antes de Lombok y solo fallaba si ninguna otra prueba había enviado un aviso antes | Falló una prueba en el contenedor Linux; ejecutada sola, falló seis de seis veces | El nombre se resuelve siempre en el hilo del worker, y la prueba ahora muestra el motivo del fallo |

**Validación:**
- La prueba que fallaba, ejecutada sola en Linux: cinco de cinco veces en verde.
- `./gradlew build`: 294 pruebas, sin fallos, en Windows y en un contenedor Linux.
- `docker compose up` y `scripts/demo.sh` de principio a fin.

## 2026-12-22 · Una clase por cada error de negocio

**Decisión de Erick:** encapsular cada error en su propia clase y dejar que un manejador central los convierta en respuestas. El manejador (`ApiErrorHandler`) ya existía; faltaban las clases.

**Generó el agente:** 11 excepciones que reemplazan a `new DomainException(código, mensaje)`. `DomainException` ahora es abstracta, así que un error genérico no compila. Las respuestas del API no cambian.

**Validación:** `./gradlew build` sin fallos, en Windows y en un contenedor Linux, y `scripts/demo.sh` de principio a fin.

## 2026-12-22 · Orden interno del dominio

**Decisión de Erick:** dentro de cada concepto del dominio, separar los archivos por tipo, porque verlos todos juntos confundía.

**Generó el agente:** los paquetes `model`, `enums`, `port` y `exception` en cada concepto, y una prueba de ArchUnit que mantiene ese orden. No cambia ninguna regla de negocio.

**Validación:** `./gradlew build` sin fallos, en Windows y en un contenedor Linux, y `scripts/demo.sh` de principio a fin.

## 2026-12-22 · Preparación del entorno

**Decisión de Erick:** agregar `scripts/init-env.sh`. El agente detectó que, si alguien copiaba `.env.example` sin cambiar los valores, el servicio no arrancaba, porque exige secretos de 32 caracteres.

**Validación:** en un clon nuevo, los tres comandos del README, sin editar nada, de principio a fin.

## 2026-12-22 · Demostración en vivo

**Decisión de Erick:** agregar una página pequeña, en tiempo real con WebFlux, con botones que llamen a los endpoints y muestren cómo cambia el pago.

**Corrección de Erick:** la primera versión no era intuitiva. Pidió el saldo en grande, los movimientos debajo, un botón para iniciar varias transacciones y otro para enviar una a mano. La página se rehízo así.

**Generó el agente:** la página, el flujo de SSE, el cliente que llama a los endpoints reales, su especificación y sus pruebas. Propuso limitarla al perfil `local` y dejar las claves en el servidor.

**Validación:**
- Un navegador real usó la página en escritorio y en tamaño de celular: pagos automáticos y, a mano, un pago normal, uno incompleto, uno repetido, uno cancelado por la red y uno falsificado. El saldo cambió solo cuando debía.
- Esa revisión encontró un error: un pago en curso borraba el mensaje de monto inválido. Se corrigió.
- `./gradlew build` sin fallos, en Windows y en un contenedor Linux.
