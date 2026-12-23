# Tareas

## 1. Base
- [x] 1.1 Especificación, instrucciones para agentes y bitácora
- [x] 1.2 Contrato OpenAPI y diccionario de errores
- [x] 1.3 Módulos Gradle, buses de command y query, reglas ArchUnit
- [x] 1.4 Dominio: orden, transferencias, máquina de estados y asientos
- [x] 1.5 Migraciones del modelo completo

## 2. Creación y consulta de órdenes
- [x] 2.1 POST /v1/payins con idempotencia y custodia simulada
- [x] 2.2 GET /v1/payins/{id} con transacciones e historial
- [x] 2.3 Logs estructurados con correlación
- [x] 2.4 Ejecución local documentada

## 3. Eventos de custodia
- [x] 3.1 Webhook con HMAC e inbox
- [x] 3.2 Worker con reintentos
- [x] 3.3 Pruebas: duplicados, desorden, reorg y montos distintos

## 4. Acreditación
- [x] 4.1 Asiento de acreditación y reverso
- [x] 4.2 Expiración programada
- [x] 4.3 Prueba de concurrencia en la acreditación
- [x] 4.4 Consulta de saldo por activo

## 5. Notificaciones y entrega
- [x] 5.1 Outbox con reintentos, backoff y firma
- [x] 5.2 Imagen Docker, integración continua y ejemplos con HMAC
- [x] 5.3 WebFlux funcional, con BlockHound en las pruebas
- [x] 5.4 Reparto de eventos con RabbitMQ
- [x] 5.5 Lectura on-chain con web3j en redes de prueba
- [x] 5.6 Página de demostración en vivo, solo en el perfil local
