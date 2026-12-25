# StockWise Backend

Spring Boot 3.5.8 with Java 21. The backend includes Spring Web,
Spring Data JPA, MySQL Connector/J, Validation, Spring Security, OAuth2 JWT
support, Flyway migrations, and DevTools.

## Run locally

Create the MySQL database once:

```sql
CREATE DATABASE stockwise CHARACTER SET utf8mb4;
```

From PowerShell:

```powershell
cd "D:\class projects\myproject\Backend"
mvn spring-boot:run
```

The application loads local values from `Backend/.env` before Spring Boot
starts. Replace its placeholder values with your existing MySQL and JWT
settings; do not commit the file. Existing process/system environment variables
take precedence. If `.env` is absent, values supplied through the environment
continue to work as before.

For the first administrator only, set these before starting:

```powershell
$env:BOOTSTRAP_ADMIN_EMAIL = "admin@your-company.com"
$env:BOOTSTRAP_ADMIN_PASSWORD = "a-unique-password-of-at-least-12-characters"
```

The startup bootstrap creates an ADMIN only when no ADMIN exists. Remove both
variables after the initial account is created. Public account registration
always creates a STAFF user.

Maven stores dependencies in `D:\Development\.m2\repository`, configured by
`.mvn/maven.config`. Compiled output is written to this project's `target`
directory.

## Authentication and authorization

- `POST /api/auth/register`: validate and create a STAFF user; returns 201 and
  a bearer token. A submitted role is not used.
- `POST /api/auth/login`: validate credentials; returns 200 with a bearer
  token. Invalid credentials return the same 401 message to avoid revealing
  whether an email exists.
- `GET /api/auth/me`: requires a valid bearer token.
- `GET /api/admin/users`: requires ADMIN and returns account details without
  password hashes.
- `GET /api/products`, `/api/products/{id}`, `/api/products/search`, and
  `/api/products/category/{category}` are available to all authenticated
  roles.
- Product creation, update, and deletion are limited to ADMIN and MANAGER.
- Inventory health, low-stock, and personal recent-movement reads are
  available to ADMIN, MANAGER, and STAFF; full and per-product movement history
  is limited to ADMIN and MANAGER. Stock-in and stock-out are available to all
  three roles, with quantity and movement-reason validation.
- Supplier and order reads are available to ADMIN, MANAGER, and STAFF.
  Supplier and order writes require ADMIN or MANAGER.
  `/api/staff/**` is reserved for   authenticated operational routes. Reports
  are read-only for ADMIN and MANAGER.
  Settings profile, password, and preferences are self-service; inventory
  settings require ADMIN/MANAGER, and user management requires ADMIN. Other
  authenticated routes are ADMIN-only by default, so new APIs must have an
  explicit role rule in `SecurityConfiguration`.

Passwords are hashed with BCrypt and must be 12–72 characters and at most
72 UTF-8 bytes. HS256 JWTs require a Base64-encoded `JWT_SECRET` containing
at least 32 random bytes, expire after 15 minutes, and are validated as
stateless bearer tokens. Password changes and role changes increment the
account's persisted token version, invalidating previously issued JWTs.
Never commit database credentials or JWT secrets.

The health endpoint remains public at `GET http://localhost:8080/api/health`.
Flyway V1 creates and tracks `app_users`; V2 creates `products`, including
non-negative field constraints and a unique SKU constraint. Product prices
use `DECIMAL(12,2)`. Product schema changes should be added as new migrations;
do not modify or drop the user migration or database.

Product routes:

- `POST /api/products` creates a product and returns 201.
- `GET /api/products` lists products; `GET /api/products/{id}` retrieves one.
- `PUT /api/products/{id}` updates a product; `DELETE /api/products/{id}`
  removes it and returns 204.
- `GET /api/products/search?keyword=...` searches product name and SKU.
- `GET /api/products/category/{category}` filters categories without case
  sensitivity.

SKU values are trimmed and stored uppercase before uniqueness checks.
`currentStock` defaults to 0; when `minimumStockLevel` is omitted, a new
product uses the persistent default threshold from `/api/settings/inventory`.
Product updates preserve that product's current minimum when the field is
omitted.
Products start at zero stock; change quantities only through inventory
operations so every adjustment has an audit record. A product with movement
history cannot be deleted.

Inventory routes:

- `POST /api/inventory/stock-in` accepts `productId`, positive `quantity`,
  `reason` (`PURCHASE`, `RETURN`, or `CORRECTION`), and optional `notes`.
- `POST /api/inventory/stock-out` accepts `productId`, positive `quantity`,
  `reason` (`SALE`, `DAMAGE`, `EXPIRED`, or `CORRECTION`), and optional
  `notes`. Removing more than available returns 409.
- `GET /api/inventory` lists movement history; `GET
  /api/inventory/product/{productId}` lists one product's movements.
- `GET /api/inventory/low-stock` lists products where stock is at or below
  the minimum. `GET /api/inventory/health` returns product health
  classifications and summary counts.

Stock operations lock the product row and save the stock change and movement
record in one transaction. The performer is taken from the verified JWT, and
stock-before/after values are calculated by the backend. V3 creates the
movement table and its foreign keys/indexes without changing product stock or
the V1/V2 migrations.

Day 5 supplier routes:

- `GET /api/suppliers` and `GET /api/suppliers/{id}` are read-only.
- `POST /api/suppliers`, `PUT /api/suppliers/{id}`, and
  `DELETE /api/suppliers/{id}` are limited to ADMIN and MANAGER. Deletion is
  rejected when an order references the supplier.

Day 5 order routes:

- `GET /api/orders`, `GET /api/orders/{id}`, and
  `GET /api/orders/customer/{customerEmail}` return order DTOs including items.
- `POST /api/orders` accepts customer details, optional `supplierId`, notes,
  and one or more `{productId, quantity}` items. Client prices are ignored;
  the service reads database prices, calculates totals, locks product rows,
  updates stock, and writes SALE movements atomically.
- `PUT /api/orders/{id}/status` accepts a status. Valid progress is
  PENDING → CONFIRMED → SHIPPED → DELIVERED. PENDING and CONFIRMED can
  transition to CANCELLED, restoring stock and recording ORDER_CANCELLED
  movements in the same transaction. Other transitions return 409.

Flyway V4 creates `suppliers`, `orders`, and `order_items`, including indexes,
constraints, and the optional supplier-to-order reference. It extends the
inventory movement reason constraint without altering V1–V3.

Day 6 predictive stock intelligence:

- Intelligence endpoints are authenticated GET-only routes available to
  ADMIN and MANAGER: `/api/intelligence/stockout`,
  `/api/intelligence/reorders`, `/api/intelligence/overstock`, and
  `/api/intelligence/dashboard`. Non-GET API methods under this path are
  denied; CORS preflight requests remain permitted.
- Demand uses OUT/SALE movement quantities from the configured lookback
  window. Delivered order quantities are added only when matching order-linked
  SALE movements do not already represent them; quantities from cancelled
  orders are excluded. Average daily demand is demand units divided by the
  observed days since product creation, capped by the lookback window.
- Stockout estimate is `currentStock / averageDailyDemand`; risk thresholds
  are CRITICAL through 3 days, HIGH through 7, MEDIUM through 14, and LOW
  beyond 14. With zero demand, days are unavailable and the response explains
  why; limited history is explicitly flagged.
- Safety stock is `ceil(averageDailyDemand * safetyStockDays)`.
  Reorder point is `ceil(averageDailyDemand * defaultLeadTimeDays) + safetyStock`.
  Recommended quantity brings stock toward
  `ceil(averageDailyDemand * targetCoverageDays) + safetyStock`, only when
  current stock is at or below the reorder point.
- Day 5 decrements stock when an order is created, so pending/confirmed order
  item quantities are reported for context but are not subtracted a second
  time. Supplier-specific lead time is not present in the existing schema;
  the configurable `defaultLeadTimeDays` is marked as a fallback in responses.
- Overstock is detected above `overstockThresholdDays` of demand coverage.
  Severity thresholds and the demand window are configurable through
  `stockwise.intelligence.*` in `application.properties`. Products with stock
  but no recorded demand are reported as critical overstock with unavailable
  coverage days.

Demand forecasting:

- `GET /api/forecasting/products` lists products available for selection.
- `GET /api/forecasting/products/{productId}` returns weekly actual demand,
  weekly model output, 7-day/30-day estimates, validation metrics, and an
  advisory stockout/reorder assessment.
- `GET /api/forecasting/demo/products` and
  `GET /api/forecasting/demo/products/{productId}` provide a separate,
  ADMIN/MANAGER-only demo path. It requires 5-10 existing catalog products,
  generates 52 weeks of reproducible synthetic stable/seasonal/fluctuating
  demand in memory, and returns results explicitly labelled
  `DEMO / SYNTHETIC DATA`. The Python demo request accepts product IDs and
  categories only; it never reads or writes orders, order items, inventory,
  or stock movements.
- Only `DELIVERED` order items are used. CANCELLED, PENDING, CONFIRMED, and
  SHIPPED orders, Stock In, and inventory movements are not demand labels.
- The local Python service compares a global Random Forest with a four-week
  moving average using chronological validation. Sparse products use a
  clearly identified baseline; products without minimum history receive no
  forecast. The API returns HTTP 503 while the Python service is unavailable.
- `order_date` is order creation time, not delivery time. Weekly forecasts
  assume even demand distribution across days. Reorder suggestions use the
  configured default lead time, safety stock, and target coverage; they never
  mutate inventory or create purchase orders.
- Real forecasting remains isolated from demo data: Demo Mode never supplies
  synthetic history to the real `/forecast` endpoint. With no delivered-order
  history, real mode continues to return `INSUFFICIENT_DATA`. Demo mode does
  not calculate stockout risk or reorder advice from synthetic demand.

Reports endpoints (all require authentication and are read-only):

- `GET /api/reports/inventory-valuation`: current stock units and product-wise
  value (`currentStock × unitPrice`).
- `GET /api/reports/sales-orders?startDate=YYYY-MM-DD&endDate=YYYY-MM-DD`:
  date-filtered counts and orders; cancelled orders are excluded from revenue.
- `GET /api/reports/stock-movements?startDate=...&endDate=...&productId=...&movementType=IN|OUT`:
  filtered movement rows and stock-in/out trends.
- `GET /api/reports/low-stock`: products where current stock is at or below
  their product-specific minimum.
- `GET /api/reports/suppliers?startDate=...&endDate=...`: associated order
  counts and delivered-order totals. End dates are inclusive; timestamps are
  bounded at the following UTC midnight.

Settings endpoints:

- `GET/PUT /api/settings/profile` edits only the authenticated user's name.
- `POST /api/settings/password` checks the current password, enforces the
  existing BCrypt password policy, hashes the new password, and revokes older
  tokens.
- `GET/PUT /api/settings/preferences` persists date format and dashboard
  visibility; currency is intentionally fixed to INR without conversion.
- `GET/PUT /api/settings/inventory` is restricted to ADMIN/MANAGER and
  persists a global new-product low-stock default, lead time, safety-stock
  days, and target coverage. Existing product minimums are not changed.
- `GET /api/settings/users` and `PUT /api/settings/users/{id}/role` are
  ADMIN-only. Role changes revoke the affected user's old tokens; self-
  demotion and removal of the final ADMIN are blocked. The current user schema
  has no activation flag, so no activate/deactivate control is exposed.
- `/api/forecasting/**` is restricted to ADMIN and MANAGER; STAFF requests are
  rejected with HTTP 403. The endpoints use DELIVERED order-item quantities
  grouped by `order_date` and send aggregated weekly demand to the local Python
  service at `127.0.0.1:8001`. The Python service does not access MySQL.

Flyway V5 (`V5__add_reports_and_settings.sql`) adds user token versions and
per-user preferences, and creates/seeds the singleton `stockwise_settings`
table. V1–V4 are unchanged. Integration tests apply the migration to H2 in
MySQL compatibility mode; the configured live MySQL database is not modified
by the test suite.

Run the clean backend test suite and package the application with:

```powershell
mvn clean test
mvn package
```

Tests cover report calculations/date filters and settings permissions,
password changes, role changes, and configured defaults. Tests use H2 and do
not modify a MySQL database. To verify actual MySQL
persistence, start the application with valid `DB_URL`, `DB_USERNAME`, and
`DB_PASSWORD` values. Keep those values and the JWT signing secret in the
ignored local `Backend/.env` file or in system environment variables; never
print or commit them. Maven's local dependency cache is configured in
`D:\Development\.m2\repository`.
