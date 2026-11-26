# Entity Relationship Diagram

All primary keys are UUIDs (`GenerationType.UUID`). Every table also has `created_at` / `updated_at` (timestamptz).

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : assigned
    USERS ||--|| CARTS : owns
    CARTS ||--o{ CART_ITEMS : contains
    BOOKS ||--o{ CART_ITEMS : "added as"
    CATEGORIES ||--o{ BOOKS : classifies
    PUBLISHERS ||--o{ BOOKS : publishes
    BOOKS }o--o{ BOOKS : "related (book_related)"
    USERS ||--o{ ADDRESSES : saves
    USERS ||--o{ ORDERS : places
    ORDERS ||--o{ ORDER_ITEMS : contains
    BOOKS ||--o{ ORDER_ITEMS : "purchased as"
    ORDERS ||--o| PAYMENTS : "paid by"
    USERS ||--|| GIFT_POINT_ACCOUNTS : has
    GIFT_POINT_ACCOUNTS ||--o{ GIFT_POINT_TRANSACTIONS : records
    ORDERS ||--o{ GIFT_POINT_TRANSACTIONS : "redeem/restore"

    USERS {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar first_name
        varchar last_name
        varchar phone
        boolean enabled
    }
    ROLES {
        uuid id PK
        varchar name UK "CUSTOMER | ADMIN"
    }
    CATEGORIES {
        uuid id PK
        varchar name UK
        varchar description
    }
    PUBLISHERS {
        uuid id PK
        varchar name UK
        varchar description
        varchar website
    }
    BOOKS {
        uuid id PK
        varchar title
        varchar author
        varchar isbn UK
        numeric price
        int stock_quantity
        numeric rating
        int rating_count
        int sold_count
        int estimated_delivery_days
        uuid category_id FK
        uuid publisher_id FK
    }
    CARTS {
        uuid id PK
        uuid user_id FK,UK
    }
    CART_ITEMS {
        uuid id PK
        uuid cart_id FK
        uuid book_id FK
        int quantity
    }
    ADDRESSES {
        uuid id PK
        uuid user_id FK
        varchar full_name
        varchar address_line
        varchar city
        boolean default_address
    }
    ORDERS {
        uuid id PK
        varchar order_number UK
        uuid user_id FK
        varchar status
        numeric subtotal
        numeric discount_amount
        numeric shipping_fee
        int points_redeemed
        numeric points_discount
        numeric total_amount
        timestamptz placed_at
        timestamptz confirmed_at
        timestamptz cancelled_at
    }
    ORDER_ITEMS {
        uuid id PK
        uuid order_id FK
        uuid book_id FK
        varchar title
        numeric unit_price
        int quantity
        numeric line_total
    }
    PAYMENTS {
        uuid id PK
        uuid order_id FK,UK
        varchar transaction_reference UK
        varchar method
        varchar status
        numeric amount
        varchar masked_instrument
    }
    GIFT_POINT_ACCOUNTS {
        uuid id PK
        uuid user_id FK,UK
        int balance "CHECK balance >= 0"
    }
    GIFT_POINT_TRANSACTIONS {
        uuid id PK
        uuid account_id FK
        uuid order_id FK
        varchar type "BONUS | REDEEM | RESTORE"
        int points
        int balance_after
    }
```

Notes:

* `ORDERS` embeds a *snapshot* of the delivery address (`shipping_*` columns), so editing or deleting an address never alters order history.
* `ORDER_ITEMS` keeps a snapshot of title/author/unit price for the same reason.
* `PAYMENTS.order_id` is unique, which enforces one payment per order at database level.
* `GIFT_POINT_TRANSACTIONS (order_id, type)` is unique, so a REDEEM or RESTORE can happen at most once per order.
