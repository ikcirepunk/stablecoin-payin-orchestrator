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

**Correcciones de Erick:** _pendiente de completar tras su revisión._

**Validación:**
- `./gradlew build`: pruebas unitarias, de arquitectura y de integración con PostgreSQL real.
- OpenSpec CLI en modo estricto.
- Un import de Spring en `domain` no compila (probado en una copia temporal).
- Arranque siguiendo el README, con creación, repetición, conflicto y consulta por `curl`. Los logs no contienen datos personales ni la API key.
