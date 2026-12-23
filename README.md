# Orquestador de pay-ins en stablecoins

Microservicio que crea órdenes de cobro en USDC o USDT, asigna una dirección de depósito, sigue las confirmaciones en la red, acredita al comercio en un ledger de partida doble y le avisa cada cambio de estado.

Java 21 · Spring Boot 4 con WebFlux funcional · PostgreSQL 17 · RabbitMQ 4 · web3j 6 · Arquitectura hexagonal con CQRS

## Ejecutar

Requisitos: Docker y una terminal con `bash`, `curl` y `openssl`. En Windows, Git Bash ya los incluye.

```bash
scripts/init-env.sh           # crea .env con secretos aleatorios; no toca uno existente
docker compose up -d --build --wait
scripts/demo.sh
```

Para verlo en vivo, abre **http://localhost:8080/demo**: el saldo del comercio en grande y, debajo, cada movimiento al instante, con WebFlux y SSE. **Iniciar** envía pagos automáticos y **Enviar** manda uno con el monto y el caso que elijas: normal, incompleto, repetido, cancelado por la red o falsificado. Todo pasa por los endpoints reales. Solo existe en el perfil `local`.

[demo.sh](scripts/demo.sh) recorre el servicio con `curl`: crea una orden, la paga, repite un evento, comprueba que se acreditó una sola vez, simula un reorg y muestra el saldo antes y después.

Para desarrollar, con JDK 21:

```bash
docker compose up -d --wait postgres rabbitmq
./gradlew :infrastructure:bootRun --args='--spring.profiles.active=local'
./gradlew build               # todas las pruebas; Testcontainers necesita Docker
```

Si los puertos están ocupados, cambia `APP_PORT`, `DB_PORT`, `DB_URL`, `RABBITMQ_PORT` o `RABBITMQ_UI_PORT` en `.env`.

La consola de RabbitMQ queda en http://localhost:15672, con el usuario y la contraseña de `.env`.

### Peticiones de ejemplo

`API_KEY` es el valor de `PAYIN_DEMO_API_KEY`.

```bash
# Crear una orden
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

# Consultar la orden y el saldo
curl http://localhost:8080/v1/payins/<payin_id> -H "X-Api-Key: $API_KEY"
curl http://localhost:8080/v1/balances/USDC -H "X-Api-Key: $API_KEY"

# Enviar un evento de custodia firmado
scripts/custody-event.sh TRANSFER_DETECTED <deposit_address> 64
```

### Consultar la red directamente

```bash
scripts/onchain.sh                          # una transferencia real de USDC de prueba en Ethereum Sepolia
scripts/onchain.sh POLYGON_AMOY <tx_hash>
```

Lee el recibo con web3j y devuelve el bloque, las confirmaciones y las transferencias ERC-20. Es solo lectura: no usa llaves ni mueve fondos. Los nodos son públicos y se cambian con `SEPOLIA_RPC_URL` y `AMOY_RPC_URL`.

### Firma HMAC

El webhook de custodia exige `X-Timestamp` (segundos epoch) y `X-Signature`. La firma cubre `<timestamp>.<cuerpo exacto>`:

```bash
timestamp=$(date +%s)
signature=$(printf '%s.%s' "$timestamp" "$body" | openssl dgst -sha256 -hmac "$CUSTODY_WEBHOOK_SECRET" | sed 's/^.*= *//')
curl http://localhost:8080/v1/webhooks/custody/simulated \
  -H "Content-Type: application/json" \
  -H "X-Timestamp: $timestamp" \
  -H "X-Signature: sha256=$signature" \
  --data-raw "$body"
```

[custody-event.sh](scripts/custody-event.sh) hace exactamente esto. Los avisos al comercio usan el mismo esquema, con un secreto propio de cada comercio: el HMAC-SHA256 en hexadecimal de su identificador con `NOTIFICATION_SIGNING_SECRET`.

## Arquitectura

Cada capa es un módulo de Gradle dentro de `src`, así que una dependencia en la dirección equivocada no compila.

```mermaid
flowchart LR
    merchant([Comercio])
    provider([Proveedor de custodia])

    subgraph infrastructure
        api[API REST: rutas funcionales]
        hook[Webhook de custodia]
        workers[Workers]
        listener[Consumidor de eventos]
        bus[CommandBus / QueryBus]
        persistence[Persistencia: JPA y JDBC]
        custody[Adaptador de custodia]
        sender[Envío de avisos]
        reader[Lectura on-chain: web3j]
    end

    subgraph application
        command[command: crear orden, recibir y procesar eventos, expirar, notificar]
        query[query: orden, saldo y transacción on-chain]
    end

    subgraph domain
        model[PayinOrder, JournalEntry y puertos]
    end

    db[(PostgreSQL: órdenes, inbox, ledger, outbox)]
    queue[[RabbitMQ: eventos por procesar]]
    chain([Redes de prueba: Sepolia y Amoy])

    merchant -->|crea y consulta| api
    provider -->|evento firmado| hook
    api & hook & workers & listener --> bus
    bus --> command & query
    command --> model
    persistence & custody -. implementan sus puertos .-> model
    persistence --> db
    custody -->|pide dirección| provider
    sender -->|aviso firmado| merchant
    workers -. publica pendientes .-> queue
    queue --> listener
    command -. a través de un puerto .-> sender
    query -. a través de un puerto .-> persistence & reader
    reader -->|consulta recibos| chain
```

| Módulo | Contiene | Depende de |
|---|---|---|
| [domain](src/domain) | Agregados, value objects, enums, puertos y excepciones, en Java puro. Un paquete por concepto de negocio | nada |
| [application](src/application) | Casos de uso, separados en `command` y `query` | domain |
| [infrastructure](src/infrastructure) | Spring Boot, HTTP, persistencia, custodia, workers y configuración | application |

### De un evento a un saldo

```mermaid
sequenceDiagram
    participant C as Custodia
    participant W as Webhook
    participant DB as PostgreSQL
    participant Q as RabbitMQ
    participant P as Consumidor
    participant N as Worker de avisos
    participant M as Comercio

    C->>W: evento + HMAC
    W->>DB: guarda en el inbox (event_id único)
    W-->>C: 202
    DB->>Q: un worker reserva y publica el identificador
    Q->>P: identificador del evento
    P->>DB: toma el evento si sigue pendiente
    rect rgba(128, 128, 128, 0.15)
        Note over P,DB: una sola transacción
        P->>DB: estado de la orden e historial
        P->>DB: asiento de partida doble
        P->>DB: aviso en el outbox
        P->>DB: evento procesado
    end
    N->>DB: reserva un aviso
    N->>M: POST firmado, sin transacción abierta
    N->>DB: entregado, o próximo intento
```

### Patrones

| Patrón | Dónde y para qué |
|---|---|
| Puertos y adaptadores | El dominio define lo que necesita; infrastructure lo implementa |
| CQRS | Los commands usan el agregado; las queries leen vistas con SQL, sin cargarlo |
| Agregado y máquina de estados | `PayinOrder` es el único que cambia su estado; toda transición no declarada falla |
| Inbox | Responder rápido al proveedor sin perder eventos |
| Consumidores en competencia | RabbitMQ reparte los eventos entre varios consumidores e instancias |
| Outbox | No avisar algo que se revirtió ni perder un aviso confirmado |
| Rutas funcionales | [ApiRoutes](src/infrastructure/src/main/java/co/tumipay/payin/infrastructure/adapter/in/web/ApiRoutes.java) es el índice del API: qué existe, quién puede usarlo y quién lo atiende |
| Strategy | Proveedor de custodia por red y formato de dirección por red |
| Idempotency key | Creación de órdenes y solicitud de direcciones |
| Circuit breaker, reintento y backoff | Llamadas a custodia y al comercio |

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

- **Los decimales dependen de la red.** USDC usa 6 en Ethereum y 7 en Stellar. Cada cuenta del ledger es de un activo en una red, y el saldo total se expresa en la mayor escala para no perder precisión.
- **La orden contiene sus transferencias.** Todos sus eventos compiten por una misma versión, y los duplicados, reorgs y pagos múltiples se resuelven en un solo lugar.
- **WebFlux en los bordes, JPA y JDBC adentro.** HTTP, workers y avisos son flujos declarativos; los casos de uso siguen siendo Java sin Reactor. El acceso a datos bloquea, así que corre en hilos propios y nunca en el event loop.
- **RabbitMQ reparte, PostgreSQL recuerda.** Un evento primero se guarda y después se publica solo su identificador. Si la cola falla o pierde un mensaje, el evento sigue pendiente y se publica otra vez; si lo repite, no se procesa dos veces.
- **Records para los datos, Lombok solo en infraestructura.** Quita constructores, getters y loggers repetidos. `@Data` y `@Setter` están bloqueados en `lombok.config`, porque un setter saltaría las reglas de la orden.
- **Nada externo dentro de una transacción.** Ni custodia ni el webhook del comercio retienen una conexión a la base.
- **La base repite las reglas críticas.** Rechaza asientos descuadrados, cambios al ledger y una segunda acreditación, aunque falle el código.

El razonamiento completo y las alternativas están en [design.md](openspec/changes/add-payin-orchestration/design.md).

## Idempotencia

| Situación | Resultado | Lo garantiza |
|---|---|---|
| Misma `Idempotency-Key` y mismo contenido | 200 con la orden original | Clave única por comercio y huella del contenido |
| Misma clave y otro contenido | 422 | Comparación de la huella |
| Otra clave con una orden del comercio ya usada | 409 | Restricción única |
| Peticiones idénticas simultáneas | Una sola orden | La segunda espera a la primera en la clave única |
| Mensaje repetido en RabbitMQ | Sin efecto | Solo se toman eventos pendientes |
| Evento de custodia repetido | 202 con `duplicate: true`, sin efecto | `(provider, event_id)` único |
| Misma transferencia en eventos distintos | Un solo pago | `(red, tx_hash, log_index)` único |
| Confirmaciones simultáneas | Una sola acreditación | Versión de la orden e índice único por orden en el ledger |
| Aviso repetido al comercio | Mismo `event_id` | El comercio lo descarta |

## Reorganizaciones de red

| La transferencia desaparece | Orden | Ledger |
|---|---|---|
| Antes de acreditar | Vuelve a AWAITING_PAYMENT | Sin cambios |
| Después de acreditar | Pasa a ON_HOLD con motivo REORG_AFTER_SETTLEMENT | Asiento de reverso; el original no se toca |
| Antes de conocerla (eventos en desorden) | Sin cambios | La detección atrasada se ignora |

Si la transacción se incluye en otro bloque, la cuenta de confirmaciones empieza de nuevo.

## Finalidad por red

| Red | Confirmaciones | Motivo |
|---|---|---|
| Ethereum | 64 | Dos épocas, el tiempo normal hasta la finalidad |
| Polygon | 128 | Valor conservador, por su historial de reorgs profundos |
| Stellar | 1 | El consenso cierra cada ledger de forma definitiva |

Se configuran en la tabla `networks`. Cada orden guarda el umbral vigente al crearse.

## Seguridad

- Secretos solo por variables de entorno. El servicio no arranca si un secreto de firma tiene menos de 32 caracteres.
- Los webhooks firman también la fecha y se rechazan después de 5 minutos. La firma se compara en tiempo constante.
- La URL de aviso la elige el comercio: se bloquean direcciones internas y no se siguen redirecciones.
- Los logs son JSON, con correlación, `payin_id` y `tx_hash`; no incluyen datos del pagador, claves ni firmas.
- La imagen corre sin privilegios, sin usuario root y con el sistema de archivos en solo lectura.

## Calidad de código

| Control | Qué evita | Dónde |
|---|---|---|
| Módulos de Gradle y ArchUnit | Dependencias prohibidas, `double` o `float`, escrituras desde una query | `./gradlew build` |
| `-Xlint:all -Werror` | Código con advertencias | `./gradlew build` |
| Pruebas unitarias del dominio, con mínimo de 90 % de líneas y 85 % de ramas | Reglas sin verificar | `./gradlew build` |
| BlockHound en las pruebas | Llamadas bloqueantes en el event loop | `./gradlew build` |
| Pruebas de integración con PostgreSQL y RabbitMQ reales | Diferencias con componentes simulados; condiciones de carrera | `./gradlew build` |
| Validación de OpenSpec y OpenAPI | Documentación que no corresponde | CI |
| gitleaks y Trivy | Secretos en el historial; dependencias vulnerables | CI |

En un equipo, todo cambio entraría por pull request, con CI en verde y revisión de otra persona. Esta prueba la desarrolló una sola persona, con commits directos en `main`. La especificación se actualiza antes que el código, según [CLAUDE.md](CLAUDE.md).

### Integración continua

**GitHub Actions**, porque vive junto al código y ofrece Docker para Testcontainers sin configuración adicional. El modelo es trunk-based: ramas cortas hacia `main`, que siempre se puede desplegar. [El flujo](.github/workflows/ci.yml) corre tres trabajos en paralelo: compilación y pruebas, contratos, y seguridad con construcción de la imagen.

Para producción faltaría el despliegue: publicar la imagen identificada por commit, desplegarla en un ambiente de pruebas y promover esa misma imagen con aprobación manual. Las migraciones deben ser compatibles con la versión anterior, para poder volver atrás.

## Supuestos

- El enunciado no dice cómo se identifica el comercio. Se usa `X-Api-Key`, de la que solo se guarda el hash.
- No hay tolerancia en el monto: una unidad mínima de diferencia lleva la orden a revisión.
- Los pagos parciales no se suman. Una segunda transferencia antes de acreditar también lleva la orden a revisión.
- Una orden expira dos minutos después de su vencimiento, para procesar antes los pagos hechos a tiempo y aún en camino.
- El webhook del comercio debe usar HTTPS.
- Las direcciones de custodia son simuladas y no tienen llave privada. **No se deben enviar fondos.**
- Las direcciones de Stellar se validan por formato, sin verificar su checksum.

## Riesgos y límites conocidos

- **Se confía en el proveedor de custodia.** Si se compromete, puede firmar pagos falsos. La lectura on-chain permite comprobar un pago a mano; en producción se compararía con la red antes de cada acreditación.
- **No hay proceso para resolver órdenes en ON_HOLD** ni para reenviar avisos agotados; hoy requiere intervención en la base.
- **Si RabbitMQ falla más de dos minutos**, una orden pagada a tiempo puede expirar antes de procesarse. El pago no se pierde: queda en ON_HOLD para revisión.
- **No hay conciliación periódica.** Si el proveedor nunca envía un evento, el pago no se detecta.
- **El saldo se suma en cada consulta.** Es exacto, pero con millones de líneas necesitará cortes periódicos.
- **Un cambio de DNS entre la verificación y el envío** podría evadir el bloqueo de direcciones internas. En producción se complementa con reglas de red de salida.
- **Los secretos se rotan con reinicio** y sin convivencia de dos secretos.

## Documentación

- [Especificación OpenSpec](openspec/changes/add-payin-orchestration/specs), [diseño](openspec/changes/add-payin-orchestration/design.md) y [tareas](openspec/changes/add-payin-orchestration/tasks.md)
- [Contrato OpenAPI](docs/api/openapi.yaml)
- [Migraciones](src/infrastructure/src/main/resources/db/migration)
- [Instrucciones para agentes de IA](CLAUDE.md) y [bitácora](docs/ai-log.md)
