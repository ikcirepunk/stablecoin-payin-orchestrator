# Bitácora de uso de IA

Agente: Claude Code. Instrucciones persistentes: [CLAUDE.md](../CLAUDE.md).

Cada entrada separa lo que generó el agente, lo que se corrigió y cómo se validó. No se entregaron al agente secretos ni datos reales.

## 2026-12-21 · Especificación y arquitectura

**Decisiones de Erick:** Java con tres capas (domain, application, infrastructure), CQRS con `command` y `query` separados, tres módulos Gradle, inbox en PostgreSQL y alcance de la primera entrega. Aprobó el plan antes de escribir código.

**Generó el agente:** la especificación OpenSpec y estas instrucciones persistentes.

**Correcciones de Erick:** _pendiente de completar tras su revisión._

**Validación:** OpenSpec CLI en modo estricto.
