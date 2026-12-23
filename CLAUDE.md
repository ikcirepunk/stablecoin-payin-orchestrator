# Instrucciones persistentes para agentes de IA

Microservicio de orquestación de pay-ins en stablecoins. Java 21, Spring Boot 4, PostgreSQL, RabbitMQ.

## Antes de tocar código
1. Lee la especificación en `openspec/changes/add-payin-orchestration/`. Si el comportamiento pedido no está ahí, actualiza primero la especificación.
2. Consulta la documentación vigente de cada librería; no asumas APIs de memoria (Spring Boot 4 usa Jackson 3 y starters modulares).

## Arquitectura (la verifican Gradle y ArchUnit)
Los módulos están en `src/`.
- `domain`: Java puro. Sin dependencias en `build.gradle.kts`. Aquí viven agregados, value objects, enums y puertos.
  Un paquete por concepto de negocio (`payin`, `ledger`...) y, dentro, `model`, `enums`, `port` y `exception`.
- `application`: solo depende de `domain`. Casos de uso separados en `command` y `query`. Sin anotaciones de framework.
  En la raíz de cada caso de uso, solo el command o query, su handler y su resultado; lo demás, en `port`, `model`, `service` y `exception`.
- `infrastructure`: Spring, JPA, HTTP y configuración. Los handlers se conectan en `config`, no con `@Component`.
- HTTP con WebFlux funcional: las rutas se declaran en `ApiRoutes` y los handlers son cadenas de `Mono`, sin `subscribe()` ni `block()`.
- Todo acceso bloqueante pasa por `Blocking` o `ReactiveBus`. Si BlockHound falla, se mueve o se elimina la llamada; no se silencia.
- Reactor no entra en `domain` ni en `application`.
- Lombok solo en `infrastructure`: `@RequiredArgsConstructor`, `@Getter`, `@NoArgsConstructor` y `@Slf4j`. `@Data` y `@Setter` no compilan. Para datos se usa `record`.
- Un command cambia estado y devuelve lo mínimo. Una query nunca escribe y devuelve vistas, no agregados.
- Cada error de negocio es una clase que extiende `DomainException`, como `PayinNotFoundException`. El dominio no conoce HTTP: `ApiErrorHandler` la traduce por su `ErrorCode`.

## Reglas no negociables
- Montos: `BigInteger` en unidades mínimas. Prohibido `double` y `float`. En JSON son texto.
- Nunca sumar montos de distinta red: USDC tiene 6 decimales en Ethereum y 7 en Stellar.
- Los estados solo cambian con métodos de `PayinOrder`. Sin setters de estado.
- El ledger solo recibe inserciones. Las correcciones son asientos de reverso.
- RabbitMQ no es fuente de verdad: un mensaje perdido o repetido no puede cambiar el resultado. Solo viaja el identificador del evento.
- La lectura on-chain es de solo lectura: prohibido firmar, enviar transacciones o manejar llaves privadas.
- Ninguna llamada externa dentro de una transacción de base de datos.
- La idempotencia se apoya en restricciones únicas de la base, no en una lectura previa.
- Logs sin secretos ni datos personales (documento, nombre, correo, API key).
- Secretos solo por variables de entorno. Nunca en código, pruebas, documentación ni prompts.

## Estilo
- Código en inglés, documentación en español.
- Nombres claros antes que comentarios. Un comentario explica el porqué, no el qué.
- Migraciones Flyway: nunca editar una ya publicada; crear otra.

## Verificación
- `./gradlew build` debe quedar en verde (requiere Docker para Testcontainers).
- Cada escenario de la especificación tiene una prueba o figura como pendiente en `tasks.md`.
- Registrar en `docs/ai-log.md` qué se generó, qué se corrigió y cómo se validó.
