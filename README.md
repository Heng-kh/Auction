# JavaEcommerce — E-Commerce Management System & Live WebSocket Auction Platform

A full-stack Java 21 Spring Boot 3.4.5 E-Commerce and Real-Time Auction platform featuring a customer storefront, a 12-module admin dashboard, dual session + stateless JWT authentication with token revocation, live SockJS/STOMP bidding, OpenAPI/Swagger documentation, and a Postman API collection.

---

## Tech Stack & Prerequisites

### Stack
- **Language & Build**: Java 21 (`<maven.compiler.release>21</maven.compiler.release>`), Maven 3.9+, explicit POJO constructors/getters/setters (no Lombok)
- **Framework**: Spring Boot 3.4.5 (`spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`, `spring-boot-starter-websocket`, `spring-boot-starter-thymeleaf`)
- **Security & JWT**: Spring Security 6, `thymeleaf-extras-springsecurity6`, JJWT `0.12.6` (HMAC-SHA256 + persistent SHA-256 `revoked_tokens` table)
- **Database**: MySQL 8.4 (`com.mysql:mysql-connector-j`) for runtime; H2 in-memory MySQL mode (`com.h2database:h2`) for automated tests
- **Frontend**: Thymeleaf, Bootstrap 5.3.3, Bootstrap Icons 1.11.3, Chart.js, SockJS + `@stomp/stompjs`, custom CSS/JS & offline SVG assets
- **API Documentation**: SpringDoc OpenAPI Starter WebMVC UI `2.8.6`

### Prerequisites
- **Java**: JDK 21 or newer
- **Maven**: Apache Maven 3.9+
- **Database**: MySQL 8.4 (e.g., Laragon MySQL 8.4 running on `localhost:3306`)

---

## Quick Start

### 1. Run with MySQL (`default` profile)
Ensure MySQL is running on `localhost:3306`. The default JDBC URL automatically creates the database (`createDatabaseIfNotExist=true`) and lets Hibernate manage schema updates (`spring.jpa.hibernate.ddl-auto=update`).

```bash
mvn spring-boot:run
```

The application starts on `http://localhost:8080`.

### 2. Environment Variable Overrides
All connection and JWT settings in `src/main/resources/application.properties` can be overridden via environment variables:

| Variable | Default Value | Description |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | HTTP server port |
| `DB_HOST` | `localhost` | MySQL host |
| `DB_PORT` | `3306` | MySQL port |
| `DB_NAME` | `ecommerce_db` | MySQL database name |
| `DB_USERNAME` | `root` | MySQL username |
| `DB_PASSWORD` | *(empty)* | MySQL password |
| `JWT_SECRET` | `ecommerceSuperSecretJwtKeyForSpringBootApplication2026LongEnoughForHS256` | HS256 signing key |

Example on Windows PowerShell:

```powershell
$env:DB_USERNAME="root"
$env:DB_PASSWORD="your_password"
$env:DB_NAME="ecommerce_db"
mvn spring-boot:run
```

### 3. Run the Automated Test Suite (`test` profile)
Tests use `src/test/resources/application-test.properties` with H2 in-memory MySQL mode (`ddl-auto=create-drop`) and require no running MySQL server:

```bash
mvn test "-Dspring.profiles.active=test"
```

Verified integration test classes (`13` tests total):
- `AuthApiIntegrationTest` (registration, login, protected access, logout token revocation)
- `CatalogAndRoleIntegrationTest` (public catalog/search, RBAC enforcement, admin CRUD)
- `CartOrderPaymentIntegrationTest` (cart operations, checkout stock deduction, cancellation stock restoration, payment completion)
- `AuctionAndBiddingIntegrationTest` (bid validation, live bid updates, auction close, winner order conversion)
- `WebUiSmokeTest` (storefront, auth redirects, customer pages, all admin modules)

---

## Seeded Demo Accounts & Sample Data

On startup, `DataSeeder` (`com.ecommerce.bootstrap.DataSeeder`) runs idempotently when the `users` table is empty and seeds:

| Username | Password | Role | Linked Customer |
| --- | --- | --- | --- |
| `admin` | `admin123` | `ROLE_ADMIN` | System Administrator |
| `customer1` | `customer123` | `ROLE_CUSTOMER` | Alice Johnson |
| `customer2` | `customer123` | `ROLE_CUSTOMER` | Bob Williams |

Additional seeded data:
- **5 Categories**: `Smartphones`, `Laptops`, `Audio`, `Wearables`, `Accessories`
- **10 Products** (with `/images/*.svg` illustrations, including `iPhone 16 Pro Max` and `Samsung Galaxy Phone S25`)
- **2 Sample Orders**: `ORD-2026-0001` (`DELIVERED`, `COMPLETED` `CREDIT_CARD` payment) and `ORD-2026-0002` (`PENDING`, `PENDING` `COD` payment)
- **3 Auctions**: 2 `ACTIVE` auctions with sample bids from `customer1` and `customer2`, and 1 `ENDED` auction with a `PENDING_PAYMENT` `AuctionWinner` record for `customer1`

---

## Database Schema (12 Core Domain Tables + JWT Revocation)

| # | Table | Entity Class | Purpose |
| --- | --- | --- | --- |
| 1 | `users` | `User` | Application accounts (`ROLE_ADMIN`, `ROLE_CUSTOMER`) |
| 2 | `categories` | `Category` | Product categories |
| 3 | `products` | `Product` | Storefront & auction product catalog |
| 4 | `customers` | `Customer` | Customer profiles (optionally linked 1:1 to `users`) |
| 5 | `carts` | `Cart` | Persistent customer shopping cart (1:1 with `customers`) |
| 6 | `cart_items` | `CartItem` | Line items in a shopping cart |
| 7 | `orders` | `Order` | Customer orders (`PENDING`, `CONFIRMED`, `SHIPPING`, `DELIVERED`, `CANCELLED`) |
| 8 | `order_items` | `OrderItem` | Line items captured at order placement |
| 9 | `payments` | `Payment` | Order payments (`COD`, `BANK_TRANSFER`, `CREDIT_CARD`, `E_WALLET`) |
| 10 | `auctions` | `Auction` | Scheduled, active, ended, or cancelled product auctions |
| 11 | `bids` | `Bid` | Bid history per auction & customer |
| 12 | `auction_winners` | `AuctionWinner` | Awarded highest bidder (`PENDING_PAYMENT`, `CONVERTED_TO_ORDER`, `FORFEITED`) |
| — | `revoked_tokens` | `RevokedToken` | SHA-256 hashes & expiration timestamps of logged-out JWTs |

---

## 12 Dashboard Modules & Web Storefront Routes

### Admin Dashboard (`/admin/**`, requires `ROLE_ADMIN`)
1. **Authentication & Identity Badge** — Sidebar user & role status (`ROLE_ADMIN`) + CSRF logout
2. **Dashboard** (`/admin/dashboard`, `/admin`) — KPI cards, Chart.js 7-day revenue & order status charts, recent orders, low-stock alerts
3. **Categories** (`/admin/categories`) — Category list, create, edit, delete
4. **Products** (`/admin/products`) — Keyword/category filtering, create/edit/delete with image URL or multipart upload (`/uploads/**`)
5. **Customers** (`/admin/customers`) — Customer directory, search, CRUD
6. **Shopping Carts** (`/admin/carts`) — Live view of customer carts and items
7. **Orders** (`/admin/orders`, `/admin/orders/{id}`) — Status filter, order detail, status transitions (auto-restoring stock on `CANCELLED`)
8. **Payments** (`/admin/payments`) — Payment ledger, record payment, status updates (advances `PENDING` orders to `CONFIRMED` on `COMPLETED`)
9. **REST API Management** (`/admin/api-management`, `/admin/api-management/postman`) — Interactive JWT API Explorer + Swagger UI link + Postman collection download
10. **Product Auctions** (`/admin/auctions`) — Create/edit/delete auctions, close or cancel auctions (scheduled transition runs every 15s via `AuctionScheduler`)
11. **Bidding Management** (`/admin/bids`) — Full bid audit log with auction filter
12. **Auction Winners** (`/admin/winners`) — Winner tracking, convert win to order, forfeit win

### Customer Storefront & Auth Routes
- **Public**: `/` & `/shop`, `/products/{id}` & `/shop/products/{id}`, `/auctions`, `/auctions/{id}`, `/login`, `/register`
- **Authenticated**: `/cart/**`, `/checkout/**`, `/my-orders`, `/my-orders/{id}`, `/my-wins`, `/my-wins/{winnerId}/create-order`, `POST /auctions/{id}/bid`

---

## REST API Reference

All REST endpoints return JSON wrapped in `ApiResponse<T>` (`{ "success", "message", "data", "timestamp", "errors" }`).

### Auth (`/api/auth`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/api/auth/register` | Public | Register a `ROLE_CUSTOMER` account + customer profile + cart (`201`) |
| `POST` | `/api/auth/login` | Public | Authenticate with username/email + password and receive JWT (`200`) |
| `POST` | `/api/auth/logout` | Authenticated | Revoke current Bearer JWT in `revoked_tokens` (`200`) |

### Categories (`/api/categories`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/categories` | Public | List categories (optional `?activeOnly=true`) |
| `GET` | `/api/categories/{id}` | Public | Get category by ID |
| `POST` | `/api/categories` | Admin | Create category (`201`) |
| `PUT` | `/api/categories/{id}` | Admin | Update category |
| `DELETE` | `/api/categories/{id}` | Admin | Delete category (`409` if products exist) |

### Products (`/api/products`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/products` | Public | List products (optional `?categoryId=`, `?activeOnly=`) |
| `GET` | `/api/products/search` | Public | Search products (`?keyword=`, `?categoryId=`, `?activeOnly=`) |
| `GET` | `/api/products/{id}` | Public | Get product by ID |
| `POST` | `/api/products` | Admin | Create product (`201`) |
| `PUT` | `/api/products/{id}` | Admin | Update product |
| `DELETE` | `/api/products/{id}` | Admin | Delete product (`409` if referenced by orders/auctions) |

### Customers (`/api/customers`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/customers` | Admin | List customers (optional `?keyword=`) |
| `GET` | `/api/customers/{id}` | Admin | Get customer by ID |
| `POST` | `/api/customers` | Admin | Create customer (`201`) |
| `PUT` | `/api/customers/{id}` | Admin | Update customer |
| `DELETE` | `/api/customers/{id}` | Admin | Delete customer (`409` if referenced by orders/bids/wins) |

### Cart (`/api/cart`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/cart` | Authenticated | Get authenticated customer's cart |
| `POST` | `/api/cart/items` | Authenticated | Add item to cart (`{ productId, quantity }`) |
| `PUT` | `/api/cart/items/{itemId}` | Authenticated | Update cart item quantity (`{ quantity }`) |
| `DELETE` | `/api/cart/items/{itemId}` | Authenticated | Remove item from cart |
| `DELETE` | `/api/cart` | Authenticated | Clear all items from cart |

### Orders (`/api/orders`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/orders` | Authenticated | List orders (Admin: all with optional `?status=`; Customer: own) |
| `GET` | `/api/orders/{id}` | Authenticated | Get order detail (Admin or owning customer) |
| `POST` | `/api/orders` | Authenticated | Create order from cart (`fromCart=true`) or explicit `items` (`201`) |
| `PUT` | `/api/orders/{id}/status` | Admin | Update order status (`{ status }`) |

### Payments (`/api/payments`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/payments` | Authenticated | List payments (Admin: all; Customer: own) |
| `GET` | `/api/payments/{id}` | Authenticated | Get payment detail (Admin or owning customer) |
| `POST` | `/api/payments` | Authenticated | Record a payment for an order (`201`) |
| `PUT` | `/api/payments/{id}/status` | Admin | Update payment status (`{ status, transactionRef }`) |

### Auctions, Bids & Winners (`/api/auctions`, `/api/auction-winners`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/auctions` | Public | List auctions (optional `?status=`) |
| `GET` | `/api/auctions/{id}` | Public | Get auction details |
| `POST` | `/api/auctions` | Admin | Create auction (`201`) |
| `PUT` | `/api/auctions/{id}` | Admin | Update auction |
| `DELETE` | `/api/auctions/{id}` | Admin | Delete auction (only if 0 bids) |
| `PUT` | `/api/auctions/{id}/close` | Admin | Close auction and award `AuctionWinner` if reserve met |
| `GET` | `/api/auctions/{id}/bids` | Public | Get bid history for an auction |
| `POST` | `/api/auctions/{id}/bids` | Authenticated | Place bid (`{ amount }`, pessimistic row lock, `201`) |
| `GET` | `/api/auction-winners` | Admin | List all auction winners |
| `GET` | `/api/auction-winners/my` | Authenticated | List authenticated customer's auction wins |
| `POST` | `/api/auction-winners/{id}/create-order` | Authenticated | Convert `PENDING_PAYMENT` win into an order (`201`) |
| `PUT` | `/api/auction-winners/{id}/forfeit` | Admin | Mark an auction win as `FORFEITED` |

### Dashboard (`/api/dashboard`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/dashboard/summary` | Admin | Get dashboard KPIs, 7-day revenue series, status counts, recent orders, low-stock products |

---

## WebSocket STOMP Real-Time Bidding

- **Handshake Endpoint**: `/ws` (SockJS enabled, `allowedOriginPatterns("*")`)
- **Message Broker**: `/topic` (application prefix `/app`)
- **Subscribed Topics**:
  - `/topic/auctions/{auctionId}` — updates for a specific auction room
  - `/topic/auctions` — updates for the auctions listing page
- **Broadcast Payload (`BidUpdateEvent`)**:
  ```json
  {
    "auctionId": 1,
    "eventType": "BID_PLACED",
    "currentPrice": 1800.00,
    "nextMinBid": 1850.00,
    "bidderName": "Alice Johnson",
    "bidTime": "2026-12-03T19:00:00",
    "totalBids": 4,
    "status": "ACTIVE",
    "winnerName": null
  }
  ```

---

## Swagger UI & Postman Collection

### Swagger / OpenAPI
- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON**: `http://localhost:8080/v3/api-docs`
- To call protected endpoints in Swagger UI:
  1. Execute `POST /api/auth/login` with `{"username": "admin", "password": "admin123"}`.
  2. Copy `data.token` from the response.
  3. Click **Authorize** at the top right, paste the JWT token into `bearerAuth`, and authorize.

### Postman Collection
- **File**: `postman/ECommerce-API.postman_collection.json` (also downloadable directly from `/admin/api-management/postman` when signed in as admin)
- **Variables**: `baseUrl` (`http://localhost:8080`) and `jwt_token`
- **Usage**:
  1. Import `postman/ECommerce-API.postman_collection.json` into Postman.
  2. Run **Auth > Login (Save JWT)** (pre-configured with `admin` / `admin123`); its test script automatically saves `data.token` into `jwt_token`.
  3. Execute any of the 45 pre-configured requests across all 9 API folders using collection-level Bearer auth.
