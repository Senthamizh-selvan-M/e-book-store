# E-Bookstore Backend

REST backend for an online book store, built as the IBM AI Specialist - Cloud FullStack capstone project.
Customers can browse and search books, manage a cart and addresses, check out, pay (simulated), cancel orders,
earn and redeem gift points, and get recommendations. Admins manage order fulfilment.

## Tech stack

| Area | Technology |
|---|---|
| Language / build | Java 17, Maven |
| Framework | Spring Boot 3.5 (Web, Data JPA, Security, Validation) |
| Database | PostgreSQL (HikariCP pool) |
| Auth | Stateless JWT (HS256, jjwt), BCrypt passwords |
| API docs | springdoc-openapi (Swagger UI) |
| Testing | JUnit 5, Mockito, Spring Security Test, JaCoCo |

## Prerequisites

* JDK 17+
* Maven 3.9+
* PostgreSQL with two databases: `ebookstore_db` (application) and `ebookstore_test_db` (integration tests only)

```sql
CREATE DATABASE ebookstore_db;
CREATE DATABASE ebookstore_test_db;
```

## Configuration

Settings are in [`application.properties`](src/main/resources/application.properties) and can be overridden with
environment variables. Do not commit real secrets.

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/ebookstore_db` | JDBC URL |
| `DB_USERNAME` | `postgres` | Database user |
| `DB_PASSWORD` | local development default | Database password |
| `JWT_SECRET` | random per start | JWT signing secret, at least 32 characters. If unset, tokens are invalidated on restart |
| `JWT_EXPIRATION_MINUTES` | `60` | Token lifetime |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:4200,http://localhost:5173` | Allowed browser origins |
| `SERVER_ADDRESS` | `127.0.0.1` | Bind address (loopback only by default) |
| `SEED_ENABLED` | `true` | Load idempotent demo data on startup |
| `SEED_ADMIN_PASSWORD` | demo default | Seeded admin password |
| `SEED_CUSTOMER_PASSWORD` | demo default | Seeded customer password |

Set strong values for the password and secret variables in any shared environment, for example in PowerShell:

```powershell
$env:DB_PASSWORD = "<your-db-password>"
$env:JWT_SECRET  = "<random-string-of-32-or-more-characters>"
```

## Run

```powershell
mvn spring-boot:run
```

The API is served at `http://localhost:8080/api/v1`.

* Swagger UI: http://localhost:8080/swagger-ui.html
* OpenAPI JSON: http://localhost:8080/v3/api-docs
* Static OpenAPI spec: [`docs/openapi.yaml`](docs/openapi.yaml)

## Demo data

With `SEED_ENABLED=true` the app creates categories, publishers, books, sample orders and these accounts:

| Role | Email |
|---|---|
| Admin | `admin@ebookstore.com` |
| Customers | `alice@ebookstore.com`, `bob@ebookstore.com`, `carol@ebookstore.com`, `david@ebookstore.com`, `erin@ebookstore.com` |

Passwords are the `SEED_ADMIN_PASSWORD` / `SEED_CUSTOMER_PASSWORD` values; the defaults are set in
[`application.properties`](src/main/resources/application.properties). They are for local demos only. Change them
(or set `SEED_ENABLED=false`) for any shared environment.

Authenticate with `POST /api/v1/auth/login`, then send `Authorization: Bearer <accessToken>`
(in Swagger UI use the **Authorize** button).

## API overview

Base path `/api/v1`. Public endpoints need no token; everything else requires a JWT.

| Area | Endpoints | Access |
|---|---|---|
| Auth | `POST /auth/register`, `POST /auth/login` | Public |
| Catalog | `GET /books`, `/books/search`, `/books/{id}`, `/books/{id}/related`, `/books/category/{id}`, `/books/publisher/{id}`, `GET /categories`, `GET /publishers` | Public |
| Profile | `GET/PUT /users/profile` | Authenticated |
| Addresses | `GET/POST /addresses`, `PUT/DELETE /addresses/{id}` | Customer |
| Cart | `GET/DELETE /cart`, `POST /cart/items`, `PUT/DELETE /cart/items/{bookId}` | Customer |
| Orders | `POST /orders/checkout`, `GET /orders`, `GET /orders/{id}`, `POST /orders/{id}/cancel`, `POST /orders/{id}/buy-again`, `GET /orders/previous-purchases` | Customer |
| Payments | `POST /payments/initiate`, `GET /payments/{id}` | Customer |
| Rewards | `GET /rewards/balance`, `GET /rewards/transactions`, `POST /rewards/redeem` | Customer |
| Recommendations | `GET /recommendations` | Customer |
| Admin | `PATCH /admin/orders/{id}/status` | Admin |

Errors are returned as a standard `ErrorResponse` JSON body; stack traces and internal messages are never exposed.

### Business rules (configurable under `app.*`)

* 5% discount on orders of 100.00 or more; free shipping from 50.00, otherwise a 4.99 fee
* One gift point is worth 0.10; new customers receive a 100-point welcome bonus
* Orders can be cancelled within 48 hours; maximum 20 units per cart item
* Simulated payments: cards ending in `0000` and UPI ids ending in `@fail` are declined (HTTP 402); other payments succeed; cash on delivery is supported

## Tests

```powershell
mvn test       # unit tests and integration tests (needs ebookstore_test_db)
mvn verify     # also enforces >= 80% line coverage on com.ebookstore.service.impl
```

Integration tests use `TEST_DB_URL`, `TEST_DB_USERNAME` and `TEST_DB_PASSWORD` (see
[`application-test.properties`](src/test/resources/application-test.properties)). They never touch the development
database. The JaCoCo report is written to `target/site/jacoco`.

### Smoke test

With the application running:

```powershell
powershell -File scripts/smoke-test.ps1
```

It exercises login, catalog, cart, checkout, payment, cancellation, rewards and admin flows against
`http://localhost:8080` and exits with the number of failed checks.

## Project structure

```
src/main/java/com/ebookstore
  config  controller  dto  entity  enums  exception  initializer
  mapper  repository  security  service(.impl)  util
docs/       architecture, ER diagram, OpenAPI spec, requirements traceability
scripts/    smoke-test.ps1
```

## Documentation

* [Architecture](docs/architecture.md): layers, design decisions, checkout sequence, order state machine, security
* [Entity-relationship diagram](docs/entity-relationship-diagram.md)
* [OpenAPI specification](docs/openapi.yaml)
* [Requirements traceability](docs/requirements-traceability.md)
