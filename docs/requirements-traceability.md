# Requirement Analysis and Traceability Matrix

PHASE 1 deliverable of the IBM Bob backend workflow (capstone slide 12).

## 1. Customer journeys (from the capstone slides)

| # | Journey step | Module |
|---|---|---|
| 1 | Login page / user authentication | A |
| 2 | Browse catalogue, categories, brands (publishers) | B |
| 3 | Select product with tentative delivery date, related products | B |
| 4 | Add products to basket, update, remove | C |
| 5 | Order history with *Buy It Again*; recommendations from order history | D |
| 6 | Select delivery address | E |
| 7 | Redeem gift points | F |
| 8 | Initiate payment with the right option, complete payment | G |
| 9 | Payment and purchase confirmation | G, H |
| 10 | Cancel order within 48 hours | H |

## 2. Entities and relationships

User, Role, Book, Category, Publisher, Cart, CartItem, Order, OrderItem, Address, Payment,
GiftPointAccount, GiftPointTransaction (see [entity-relationship-diagram.md](entity-relationship-diagram.md)).

## 3. Business rules

| ID | Rule | Enforced in |
|---|---|---|
| BR-01 | Email is unique; duplicate registration is rejected (409) | `AuthServiceImpl`, unique index `uk_users_email` |
| BR-02 | Passwords are BCrypt hashed; never returned | `AuthServiceImpl`, `SecurityConfig` |
| BR-03 | A customer can only see/modify own cart, addresses, orders, payments, rewards | all services query by authenticated `userId` (404 otherwise) |
| BR-04 | Cart quantity must be 1..20 and not exceed available stock | `CartServiceImpl` |
| BR-05 | Cart totals: subtotal, promotional discount, shipping fee, final value | `PricingCalculator` |
| BR-06 | Checkout needs a non-empty cart, an owned address and sufficient stock | `OrderServiceImpl.checkout` |
| BR-07 | Stock is reserved at checkout with pessimistic row locks (no overselling) | `BookRepository.findAllByIdForUpdate` |
| BR-08 | Points: balance must cover request, discount never exceeds payable item value, no negative balance (DB check) | `RewardServiceImpl` |
| BR-09 | Points are applied once per order and deducted only on order confirmation | `RewardServiceImpl`, unique `(order_id, type)` |
| BR-10 | One payment per order; duplicates rejected (409) | `PaymentServiceImpl`, unique `order_id` |
| BR-11 | Failed payment never confirms an order; stock is released, order -> `PAYMENT_FAILED` | `PaymentServiceImpl` |
| BR-12 | Card numbers/CVV are never accepted or stored, only last four digits | `PaymentInitiateRequest` |
| BR-13 | COD orders are confirmed immediately with payment `PENDING_COD` | `PaymentServiceImpl` |
| BR-14 | Cancellation only within 48h of purchase, never for `DELIVERED`, `CANCELLED`, `PAYMENT_FAILED` | `OrderServiceImpl.cancelOrder` |
| BR-15 | Cancellation restores stock and redeemed points and refunds/cancels payment | `OrderServiceImpl.cancelOrder` |
| BR-16 | Recommendations exclude out-of-stock, purchased and in-cart books | `RecommendationServiceImpl` |
| BR-17 | Only ADMIN can change fulfilment status (CONFIRMED -> PROCESSING -> SHIPPED -> DELIVERED) | `SecurityConfig`, `OrderServiceImpl.updateStatus` |

## 4. Traceability matrix

| Requirement | API operation(s) | Implementation | Tests |
|---|---|---|---|
| Registration, login, JWT (A) | `POST /auth/register`, `POST /auth/login` | `AuthController`, `AuthServiceImpl`, `JwtService`, `JwtAuthenticationFilter` | `AuthServiceImplTest`, `JwtServiceTest`, `AuthApiIntegrationTest` |
| Profile (A) | `GET/PUT /users/profile` | `UserController`, `UserServiceImpl` | `UserServiceImplTest`, `AuthApiIntegrationTest` |
| RBAC (A, security) | `PATCH /admin/orders/{id}/status` | `SecurityConfig`, `AdminOrderController` | `SecurityIntegrationTest` |
| Catalogue, search, filters, sorting, paging (B) | `GET /books`, `/books/search`, `/books/{id}`, `/books/category/{id}`, `/books/publisher/{id}` | `BookController`, `BookServiceImpl`, `BookSpecifications` | `BookServiceImplTest`, `BookApiIntegrationTest`, `BookRepositoryIntegrationTest` |
| Related books (B) | `GET /books/{id}/related` | `BookServiceImpl.getRelatedBooks` | `BookServiceImplTest`, `BookApiIntegrationTest` |
| Categories / publishers (B) | `GET /categories`, `/publishers` (+`/{id}`) | `CategoryController`, `PublisherController` | `BookApiIntegrationTest` |
| Cart (C) | `GET/DELETE /cart`, `POST /cart/items`, `PUT/DELETE /cart/items/{bookId}` | `CartController`, `CartServiceImpl` | `CartServiceImplTest`, `CartApiIntegrationTest` |
| Order history, previous purchases, Buy It Again (D) | `GET /orders`, `/orders/{id}`, `/orders/previous-purchases`, `POST /orders/{id}/buy-again` | `OrderController`, `OrderServiceImpl` | `OrderServiceImplTest`, `OrderFlowIntegrationTest` |
| Recommendations (D) | `GET /recommendations` | `RecommendationController`, `RecommendationServiceImpl` | `RecommendationServiceImplTest`, `OrderFlowIntegrationTest` |
| Addresses (E) | `GET/POST /addresses`, `PUT/DELETE /addresses/{id}` | `AddressController`, `AddressServiceImpl` | `AddressServiceImplTest`, `OrderFlowIntegrationTest` |
| Gift points (F) | `GET /rewards/balance`, `/rewards/transactions`, `POST /rewards/redeem` | `RewardController`, `RewardServiceImpl` | `RewardServiceImplTest`, `OrderFlowIntegrationTest` |
| Payments (G) | `POST /payments/initiate`, `GET /payments/{id}` | `PaymentController`, `PaymentServiceImpl`, `SimulatedPaymentGateway` | `PaymentServiceImplTest`, `OrderFlowIntegrationTest` |
| Checkout, confirmation, cancellation (H) | `POST /orders/checkout`, `POST /orders/{id}/cancel` | `OrderServiceImpl` | `OrderServiceImplTest`, `OrderFlowIntegrationTest` |
| Validation + error handling | all | `GlobalExceptionHandler`, Jakarta validation | `GlobalExceptionHandlerTest`, integration tests |
| Swagger / OpenAPI | `/swagger-ui/index.html`, `/v3/api-docs` | `OpenApiConfig`, springdoc annotations | `OpenApiIntegrationTest` |
| Seed data | - | `DataInitializer` | verified on the dev database (see README) |
| DB integrity & rollback | - | entities, constraints | `DatabaseIntegrityIntegrationTest` |

## 5. Security requirements

JWT (HS256, secret from `JWT_SECRET`), BCrypt, stateless sessions, 401/403 JSON handlers, CORS allow-list,
public: auth, Swagger/OpenAPI, catalogue GETs; everything else authenticated; `/admin/**` requires ADMIN.
Sensitive payment data is never stored or logged.

## 6. Engineering decisions for ambiguous requirements

| Topic | Decision |
|---|---|
| Spring Boot version | 3.5.16 (latest 3.x as required); springdoc 2.10.1 matches Boot 3.5 |
| Catalogue access | Catalogue/category/publisher GETs are public (browse before login). Everything customer-specific is protected. |
| Stock reservation | Reserved (decremented) at checkout, released on payment failure, cancellation or superseded checkout |
| Cart clearing | Cleared when the order is confirmed, so a failed payment leaves the cart intact |
| Payment failure | Persisted as `FAILED`, order -> `PAYMENT_FAILED`; API answers HTTP 402 |
| `POST /rewards/redeem` | Applies points to a `PENDING_PAYMENT` order (once); points are deducted on confirmation. `pointsToRedeem` at checkout is a shortcut for the same logic |
| Point value | `app.rewards.point-value` (default 0.10 per point); welcome bonus of 100 points on registration |
| Discounts | `app.pricing.*`: 5% promotional discount for subtotal >= 100, flat shipping 4.99 below 50 |
| Cross-customer access | Returns 404 (does not reveal that another customer's resource exists) |
| Cancellation | `CONFIRMED`/`PROCESSING`/`SHIPPED`/`PENDING_PAYMENT` within 48h of `placedAt` |
| Shipping address on order | Snapshot embedded in the order (address edits/deletes do not alter history) |
| Order status `CREATED` | Initial in-memory state, moved to `PENDING_PAYMENT` in the same checkout transaction |
| JWT secret default | If `JWT_SECRET` is unset, a random per-start secret is generated (tokens are invalidated at restart); no secret is committed |
| Flyway | Not enabled locally (`ddl-auto=update` requested); migration approach documented in `docs/database-design.md` |
