# Orquestador de pay-ins en stablecoins

Microservicio que crea órdenes de cobro en USDC o USDT, asigna una dirección de depósito, sigue las confirmaciones en la red y acredita al comercio en un ledger de partida doble.

**Estado:** la arquitectura, el dominio completo, el modelo de datos y la creación y consulta de órdenes están terminados. Faltan el webhook de custodia, la acreditación, las notificaciones y el saldo; el detalle está en [tasks.md](openspec/changes/add-payin-orchestration/tasks.md).

## Ejecutar

Requisitos: JDK 21 y Docker.

```bash
cp .env.example .env                 # reemplaza los valores change-me
docker compose up -d --wait
./gradlew :infrastructure:bootRun --args='--spring.profiles.active=local'
```

En PowerShell usa `Copy-Item .env.example .env` y `.\gradlew.bat`. Si el puerto 5432 está ocupado, cambia `DB_PORT` y `DB_URL` en `.env`.

Crear una orden (`API_KEY` es el valor de `PAYIN_DEMO_API_KEY`):

```bash
curl -i http://localhost:8080/v1/payins \
  -H "X-Api-Key: $API_KEY" \
  -H "Idempotency-Key: demo-key-0001" \
  -H "Content-Type: application/json" \
  -d '{
    "merchant_order_id": "ORDER-1001",
    "expected_amount": "1000000",
    "asset": "USDC",
    "network": "ETHEREUM",
    "country": "CO",
    "webhook_url": "https://merchant.example/webhooks/payins",
    "payer": {
      "document_type": "CC",
      "document_number": "1000000001",
      "full_name": "Ada Prueba",
      "email": "ada@example.com"
    }
  }'
```

Consultarla:

```bash
curl http://localhost:8080/v1/payins/<payin_id> -H "X-Api-Key: $API_KEY"
```

Pruebas, con Docker encendido: `./gradlew build`.

## Arquitectura

Hexagonal con CQRS. Cada capa es un módulo de Gradle, así que una dependencia en la dirección equivocada no compila.

```mermaid
flowchart LR
    merchant([Comercio]) -->|REST| web
    subgraph infrastructure
        web[Adaptador web] --> buses[CommandBus / QueryBus]
        jpa[Persistencia: JPA y JDBC]
        custody[Custodia simulada]
    end
    subgraph application
        command[command: crear orden]
        query[query: consultar orden]
    end
    subgraph domain
        order[PayinOrder]
        ledger[JournalEntry]
        ports{{Puertos}}
    end
    buses --> command & query
    command --> order & ports
    jpa -.implementa.-> ports
    custody -.implementa.-> ports
    query -->|vistas| jpa
    jpa --> db[(PostgreSQL)]
```

| Módulo | Contiene | Depende de |
|---|---|---|
| [domain](domain) | Agregados, value objects, enums y puertos | nada |
| [application](application) | Casos de uso en `command` y `query` | domain |
| [infrastructure](infrastructure) | Spring Boot, HTTP, JPA, JDBC y custodia | application |

**Patrones:** puertos y adaptadores, CQRS, agregado, value object, máquina de estados, repositorio, strategy (proveedor por red y formato de dirección), idempotency key. Inbox y outbox ya tienen sus tablas.

## Máquina de estados

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> AWAITING_PAYMENT: dirección asignada
    CREATED --> FAILED: custodia rechaza o vence sin dirección
    AWAITING_PAYMENT --> DETECTED: transferencia válida
    AWAITING_PAYMENT --> EXPIRED: vence
    AWAITING_PAYMENT --> ON_HOLD: monto distinto o pago tardío
    AWAITING_PAYMENT --> FAILED
    DETECTED --> CONFIRMED: confirmaciones completas
    DETECTED --> AWAITING_PAYMENT: reorg
    DETECTED --> ON_HOLD: segunda transferencia
    DETECTED --> FAILED
    CONFIRMED --> SETTLED: asiento registrado
    CONFIRMED --> AWAITING_PAYMENT: reorg
    CONFIRMED --> ON_HOLD: segunda transferencia
    CONFIRMED --> FAILED
    SETTLED --> ON_HOLD: reorg, con asiento de reverso
    EXPIRED --> ON_HOLD: pago tardío
    ON_HOLD --> AWAITING_PAYMENT: reorg de un pago no acreditado
    FAILED --> [*]
```

## Decisiones principales

- **Los decimales dependen de la red.** USDC usa 6 en Ethereum y 7 en Stellar. Las cuentas del ledger son por activo y red, para no sumar unidades de distinta escala.
- **La orden contiene sus transferencias.** Todos sus eventos compiten por una misma versión, y los duplicados, reorgs y pagos múltiples se resuelven en un solo lugar.
- **Custodia se llama fuera de transacción.** La orden ya está guardada; si el proveedor falla, repetir la petición la completa.
- **La base repite las reglas críticas.** Rechaza asientos descuadrados, cambios al ledger y una segunda acreditación, aunque falle el código.

El razonamiento completo, la finalidad por red y los riesgos están en [design.md](openspec/changes/add-payin-orchestration/design.md).

## Idempotencia

| Situación | Resultado |
|---|---|
| Misma clave y mismo contenido | 200 con la orden original |
| Misma clave y otro contenido | 422 |
| Otra clave con una orden del comercio ya usada | 409 |
| Peticiones idénticas simultáneas | Una sola orden; una respuesta 201 y las demás 200 |

## Supuestos

- El enunciado no dice cómo se identifica el comercio. Se usa `X-Api-Key`, de la que solo se guarda el hash.
- No hay tolerancia en el monto: una unidad mínima de diferencia lleva la orden a revisión.
- Los pagos parciales no se suman.
- El webhook del comercio debe usar HTTPS.
- Las direcciones de custodia son simuladas y no tienen llave privada. **No se deben enviar fondos.**
- Las direcciones de Stellar se validan por formato, sin verificar su checksum.

## Documentación

- [Especificación](openspec/changes/add-payin-orchestration/specs)
- [Contrato OpenAPI](docs/api/openapi.yaml)
- [Migraciones](infrastructure/src/main/resources/db/migration)
- [Instrucciones para agentes de IA](CLAUDE.md) y [bitácora](docs/ai-log.md)
