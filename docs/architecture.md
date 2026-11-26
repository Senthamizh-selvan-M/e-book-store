# Architecture

## 1. Style

Layered, modular Spring Boot 3.5 monolith (Java 17 target, Maven), REST over JSON, stateless JWT security,
PostgreSQL via Spring Data JPA / Hibernate (HikariCP pool).

```mermaid
flowchart LR
    Client[Swagger UI / Insomnia / Front end] -->|HTTPS+JWT| F[JwtAuthenticationFilter]
    F --> C[Controllers<br/>HTTP only]
    C --> S[Services<br/>business rules, @Transactional]
    S --> R[Repositories<br/>Spring Data JPA]
    R --> DB[(PostgreSQL<br/>ebookstore_db)]
    S --> G[PaymentGateway<br/>simulated]
    C -. DTOs .-> M[Mappers]
    S -. entities .-> M
    EX[GlobalExceptionHandler] -.-> C
```

## 2. Package structure (`com.ebookstore`)

| Package | Responsibility |
|---|---|
| `config` | `AppProperties` (typed `app.*` settings), `OpenApiConfig`, `ClockConfig` |
| `controller` | REST endpoints, validation triggers, Swagger annotations. No business logic |
| `service` / `service.impl` | Interfaces and implementations of business logic and transactions |
| `repository` | Spring Data JPA repositories, JPQL queries, `BookSpecifications` |
| `entity` | JPA entities (never exposed through the API) |
| `dto.request` / `dto.response` | Immutable Java records for API contracts |
| `mapper` | Entity -> DTO mapping components |
| `security` | JWT service/filter, `UserPrincipal`, `SecurityConfig`, 401/403 handlers |
| `exception` | Custom exceptions and `@RestControllerAdvice` |
| `enums` | Domain enumerations |
| `util` | `PricingCalculator`, `ReferenceGenerator` |
| `initializer` | Idempotent seed data runner |

## 3. Key design decisions

| # | Decision | Rationale |
|---|---|---|
| 1 | Constructor injection everywhere, interface + impl services | SOLID (DIP), easy Mockito tests |
| 2 | Records for DTOs; manual mappers | Immutability, no extra dependency |
| 3 | `spring.jpa.open-in-view=false` | No lazy loading outside the transaction; DTOs are built inside services |
| 4 | Pessimistic write locks on `books` rows (sorted by id) during checkout, payment failure and cancellation | Prevents overselling and deadlocks |
| 5 | Pessimistic lock on the `orders` row when initiating payment, plus unique `payments.order_id` | Duplicate-payment prevention in concurrent requests |
| 6 | Pessimistic lock on `gift_point_accounts` row and `CHECK (balance >= 0)` | No negative balances, no double spending |
| 7 | `OrderLifecycleService` centralises confirm / payment-failed / cancel transitions | One implementation of the side effects (stock, points, payment, cart) shared by order and payment services |
| 8 | `PaymentGateway` abstraction with `SimulatedPaymentGateway` | Replaceable by a real provider; sensitive data never enters the system |
| 9 | JWT carries `userId`, `email`, `roles`; filter builds the principal from claims | No DB hit per request; ownership enforced in services via `userId` |
| 10 | Cross-customer access returns 404 | Does not leak existence of other customers' data |
| 11 | `PaymentFailedException` has `noRollbackFor` on the payment transaction | The FAILED payment and the released stock are committed while the API returns 402 |
| 12 | Order stores snapshots (address, item title/price) | Immutable order history |
| 13 | Deterministic recommendation scoring (category x3, author x4, publisher x1, + rating) | Explainable, testable, no external AI |

## 4. Checkout and payment sequence

```mermaid
sequenceDiagram
    participant C as Customer
    participant O as OrderService
    participant P as PaymentService
    participant L as OrderLifecycleService
    participant DB as PostgreSQL
    C->>O: POST /orders/checkout (addressId, pointsToRedeem?)
    O->>DB: lock books FOR UPDATE, reserve stock
    O->>DB: save order PENDING_PAYMENT
    O-->>C: 201 OrderResponse
    C->>P: POST /payments/initiate (orderId, method)
    P->>DB: lock order, ensure no payment exists
    alt success / COD
        P->>L: confirm(order)
        L->>DB: CONFIRMED, deduct points, clear cart, bump sold_count
        P-->>C: 201 PaymentResponse (SUCCESS / PENDING_COD)
    else failure
        P->>L: markPaymentFailed(order)
        L->>DB: PAYMENT_FAILED, release stock
        P-->>C: 402 error (payment row FAILED is committed)
    end
    C->>O: POST /orders/{id}/cancel (within 48h)
    O->>L: cancel(order)
    L->>DB: CANCELLED, restore stock, restore points, REFUNDED/CANCELLED payment
```

## 5. Order state machine

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PENDING_PAYMENT : checkout
    PENDING_PAYMENT --> CONFIRMED : payment SUCCESS / COD
    PENDING_PAYMENT --> PAYMENT_FAILED : payment FAILED
    PENDING_PAYMENT --> CANCELLED : cancel / superseded checkout
    CONFIRMED --> PROCESSING : admin
    PROCESSING --> SHIPPED : admin
    SHIPPED --> DELIVERED : admin
    CONFIRMED --> CANCELLED : cancel <= 48h
    PROCESSING --> CANCELLED : cancel <= 48h
    SHIPPED --> CANCELLED : cancel <= 48h
```

## 6. Security architecture

* `SecurityFilterChain`: stateless, CSRF disabled (no cookies/sessions; token in `Authorization` header), CORS allow-list from `app.cors.allowed-origins`.
* Public: `/api/v1/auth/**`, `GET /api/v1/books/**`, `/categories/**`, `/publishers/**`, Swagger UI and `/v3/api-docs/**`.
* `/api/v1/admin/**` requires `ROLE_ADMIN`; customer features require `ROLE_CUSTOMER`; profile requires any authenticated user.
* 401 and 403 are returned as the standard `ErrorResponse` JSON by `RestAuthenticationEntryPoint` / `RestAccessDeniedHandler`.
* Passwords: BCrypt. JWT: HS256, secret from `JWT_SECRET` (min 32 chars). If it is unset a random per-start secret is generated.
* Payments: only last-four digits / masked UPI id are accepted and stored; request bodies are never logged.

## 7. Configuration

All settings live in `application.properties` with environment overrides:
`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `JWT_EXPIRATION_MINUTES`, `CORS_ALLOWED_ORIGINS`,
`SEED_ENABLED`, `SEED_ADMIN_PASSWORD`, `SEED_CUSTOMER_PASSWORD`.
