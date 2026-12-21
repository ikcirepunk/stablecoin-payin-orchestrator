# Tareas

## 1. Base
- [x] 1.1 Especificación, instrucciones para agentes y bitácora
- [x] 1.2 Contrato OpenAPI y diccionario de errores
- [ ] 1.3 Módulos Gradle, buses de command y query, reglas ArchUnit
- [ ] 1.4 Dominio: orden, transferencias, máquina de estados y asientos
- [ ] 1.5 Migraciones del modelo completo

## 2. Creación y consulta de órdenes
- [ ] 2.1 POST /v1/payins con idempotencia y custodia simulada
- [ ] 2.2 GET /v1/payins/{id} con transacciones e historial
- [ ] 2.3 Logs estructurados con correlación
- [ ] 2.4 Ejecución local documentada

## 3. Eventos de custodia
- [ ] 3.1 Webhook con HMAC e inbox
- [ ] 3.2 Worker con reintentos
- [ ] 3.3 Pruebas: duplicados, desorden, reorg y montos distintos

## 4. Acreditación
- [ ] 4.1 Asiento de acreditación y reverso
- [ ] 4.2 Expiración programada
- [ ] 4.3 Prueba de concurrencia en la acreditación
- [ ] 4.4 Consulta de saldo por activo

## 5. Notificaciones y entrega
- [ ] 5.1 Outbox con reintentos, backoff y firma
- [ ] 5.2 Imagen Docker, integración continua y ejemplos con HMAC
