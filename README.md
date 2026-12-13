# Reactive Order & Inventory Platform

Plataforma de microservicios reactiva en **Java 17** con **Spring Boot 3**, **Spring WebFlux**, **Spring Cloud Gateway**, **Spring Security OAuth 2.0 / JWT (Keycloak)**, **Spring Data R2DBC (PostgreSQL)**, **AOP reactivo**, **MapStruct** y **Docker Compose**.

## Arquitectura

```text
Cliente / Postman
   │  Authorization: Bearer <JWT>
   │  X-Trace-Id: <UUID opcional>
   ▼
[ api-gateway :8080 ]  ──(JWKS)──▶ [ keycloak :8180 (orders-realm) ]
   │
   ├── /api/v1/orders/**    ──▶ [ order-service :8081 ] ──▶ [ order-db (PostgreSQL) ]
   │                                  │ (WebClient no bloqueante + X-Trace-Id)
   │                                  ▼
   └── /api/v1/inventory/** ──▶ [ inventory-service :8082 ] ──▶ [ inventory-db (PostgreSQL) ]
```

### Decisiones técnicas clave
- **Cero llamadas bloqueantes:** Toda la capa web (`WebFlux` / `Spring Cloud Gateway`), cliente HTTP (`WebClient`) y persistencia (`Spring Data R2DBC`) operan de forma reactiva.
- **Único punto de entrada público (`api-gateway`):** Valida tokens JWT emitidos por Keycloak, genera/propaga `X-Trace-Id` y lo devuelve en todas las respuestas y errores sin lógica de negocio ni composición tipo BFF.
- **Trazabilidad end-to-end (`X-Trace-Id`):** Propagación automática entre HTTP headers, Reactor `Context` y Logback `MDC` (`traceId=%X{traceId:-N/A}`), más aspecto AOP no bloqueante sobre controladores y servicios reactivos.
- **Consistencia de inventario:** `inventory-service` realiza descuento atómico mediante `UPDATE ... WHERE sku = :sku AND available_quantity >= :quantity` dentro de una transacción R2DBC (ordenando SKUs para evitar deadlocks). Al cancelar un pedido `CONFIRMED`, `order-service` libera el stock mediante `POST /api/v1/inventory/release`.
- **Persistencia de fallos (`FAILED` + `409`):** Si `inventory-service` responde `STOCK_INSUFFICIENT`, `order-service` registra la transición `PENDING -> FAILED` en su historial usando límites transaccionales explícitos (`TransactionalOperator`) y responde `409 Conflict` con el formato JSON estándar.

---

## Arranque rápido con Docker Compose

```bash
docker compose up --build
```

Servicios expuestos en el host:
- **API Gateway:** `c`
- **Swagger UI (unificado en Gateway):** `http://localhost:8080/swagger-ui.html`
- **Keycloak:** `http://localhost:8180` (realm `orders-realm` preimportado)

---

## Autenticación y pruebas rápidas (`curl`)

### 1. Obtener JWT desde Keycloak
```bash
TOKEN=$(curl -s -X POST http://localhost:8180/realms/orders-realm/protocol/openid-connect/token \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=password" \
  -d "client_id=orders-client" \
  -d "client_secret=orders-secret" \
  -d "username=demo-user" \
  -d "password=demo123" | jq -r '.access_token')
```

### 2. Crear un pedido (`201 Created`, estado `CONFIRMED`)
```bash
curl -i -X POST http://localhost:8080/api/v1/orders \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -H "X-Trace-Id: demo-trace-001" \
  -d '{"customerId":"cust-1001","items":[{"sku":"SKU-LAPTOP-01","quantity":1}]}'
```

### 3. Probar stock insuficiente (`409 Conflict`, guardado como `FAILED`)
```bash
curl -i -X POST http://localhost:8080/api/v1/orders \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -H "X-Trace-Id: demo-trace-409" \
  -d '{"customerId":"cust-1001","items":[{"sku":"SKU-OUT-OF-STOCK","quantity":1}]}'
```

### 4. Consultar historial y cancelar pedido
```bash
curl -s http://localhost:8080/api/v1/orders/<ORDER_ID>/history \
  -H "Authorization: Bearer $TOKEN"

curl -i -X PATCH http://localhost:8080/api/v1/orders/<ORDER_ID>/cancel \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"reason":"Customer cancelled"}'
```

---

## Formato estándar de error

```json
{
  "timestamp": "2026-12-12T12:30:00.123Z",
  "status": 409,
  "code": "STOCK_INSUFFICIENT",
  "message": "Insufficient stock for SKU SKU-OUT-OF-STOCK: requested=1, available=0",
  "traceId": "demo-trace-409"
}
```

Códigos soportados: `VALIDATION_ERROR` (400), `INVALID_REQUEST` (400/404), `UNAUTHORIZED` (401), `FORBIDDEN` (403), `ORDER_NOT_FOUND` (404), `PRODUCT_NOT_FOUND` (404), `STOCK_INSUFFICIENT` (409), `ORDER_ALREADY_CANCELLED` (409), `INVALID_ORDER_TRANSITION` (409), `INVENTORY_SERVICE_UNAVAILABLE` (503), `SERVICE_UNAVAILABLE` (503), `INTERNAL_ERROR` (500).

---

## Colección de Postman y Pruebas Unitarias/Integración

- **Postman:** Importa [`postman/reactive-orders.postman_collection.json`](postman/reactive-orders.postman_collection.json). Ejecuta primero `0. Auth - Get JWT Token (Keycloak)` para poblar automáticamente `access_token`.
- **Tests con Maven (JUnit 5 + `StepVerifier` + `WebTestClient` + R2DBC H2):**
  ```bash
  mvn test
  ```
  Si no tienes Maven instalado en tu máquina pero sí Docker, puedes ejecutar todos los tests con:
  ```bash
  docker run --rm -v "${PWD}:/workspace" -w /workspace maven:3.9.9-eclipse-temurin-17 mvn test
  ```
