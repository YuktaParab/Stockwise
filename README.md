# StockWise

StockWise is a full-stack inventory and order management application with
explainable, formula-based stock intelligence and local ML demand forecasting.
It helps teams maintain an
accurate product catalog, record and audit stock movements, fulfil customer
orders without overselling, and identify stockout and overstock risks.

## Problem statement

Small inventory workflows often rely on disconnected spreadsheets and manual
stock counts. This makes it difficult to track who changed stock, prevent
orders from exceeding available inventory, or identify replenishment needs
early. StockWise centralizes these operations and makes its inventory
recommendations traceable to recorded demand.

## Objectives

- Secure access with JWT authentication and ADMIN, MANAGER, and STAFF roles.
- Maintain products, suppliers, customer orders, and inventory movement
  history in MySQL.
- Keep order creation, stock deduction, cancellation, and stock restoration
  transactional and auditable.
- Present transparent demand-based predictions without paid or cloud AI
  services.

## Features

- Registration, login, signed JWTs, and role-based API permissions.
- Product search, filtering, and role-limited product CRUD.
- Stock-in, stock-out, low-stock alerts, health classifications, and movement
  history.
- Supplier management and order lifecycle management, including safe
  cancellation and stock restoration.
- Predictive Intelligence page with stockout risk, reorder recommendations,
  overstock analysis, and calculation explanations.
- Demand Forecasting page using delivered customer-order history, a
  chronologically evaluated moving-average baseline, and a local Random Forest
  when history supports it, plus a separately labelled synthetic Demo Mode.
- Reports page with live inventory valuation, order and movement trends,
  low-stock analysis, supplier totals, date filters, and CSV export.
- Settings for profile name, password, ADMIN role management, persistent
  inventory defaults, and per-user display preferences.
- Responsive React pages with loading, error, and empty states.

## Technology stack

| Layer | Technologies |
| --- | --- |
| Frontend | React 19, Vite, React Router, Axios, Recharts, CSS |
| Backend | Java 21, Spring Boot 3.5.8, Spring Web, Spring Data JPA, Spring Security |
| Forecasting | Python 3.10+, FastAPI, Pandas, scikit-learn |
| Authentication | JWT bearer tokens, HS256, BCrypt password hashing |
| Database | MySQL 8, Flyway migrations; H2 for integration tests |
| Build tools | Maven, npm |

No paid APIs, cloud ML services, or external AI models are used. The base
stylesheet currently loads optional Google Fonts; system font fallbacks are
provided.

## System architecture

```text
React browser application
        │ Axios requests with JWT bearer token
        ▼
Spring Boot REST controllers ── Spring Security role checks
        │
        ▼
Services (validation, transactions, stock calculations)
        │ Spring Data JPA
        ▼
MySQL stockwise database ◄── Flyway schema migrations
        │ delivered order-item demand aggregates
        ▼
Spring Boot ── loopback-only HTTP ──► local Python forecasting service
                                      (Pandas / scikit-learn)
```

The backend runs Flyway migrations at startup and validates entity mappings
against the resulting schema. Automated integration tests use an isolated
in-memory H2 database in MySQL compatibility mode; they do not modify the
configured MySQL database. The Python service receives aggregated weekly
demand and product category/ID for real forecasts. Demo requests contain only
existing product IDs and categories; the Python service creates demo demand
in memory without querying or writing to MySQL. It has no database
credentials, binds to `127.0.0.1`, and does not persist forecasts.

## Project structure

```text
myproject/
├── Backend/
│   ├── Dockerfile
│   ├── .dockerignore
│   ├── src/main/java/com/stockwise/  # Controllers, services, entities, DTOs
│   ├── src/main/resources/           # Spring configuration and Flyway SQL
│   ├── src/test/java/                # Backend integration and formula tests
│   ├── .env                          # Local-only settings; do not commit
│   └── pom.xml
├── Frontend/
│   ├── Dockerfile
│   ├── .dockerignore
│   ├── nginx.conf
│   ├── src/api/                      # Axios client and auth token handling
│   ├── src/auth/                     # Authentication context
│   ├── src/components/
│   ├── src/pages/
│   ├── src/styles/
│   └── package.json
├── DemandForecasting/                # Python forecasting API and Dockerfile
├── compose.yaml
├── .env.example
├── .gitignore
└── README.md
```

## Database schema overview

Flyway owns schema evolution. Existing migrations are V1–V5; do not edit
applied migrations or reset the database.

| Table | Purpose and key relationships |
| --- | --- |
| `app_users` | User identity, BCrypt password hash, and role |
| `products` | Product catalog, unique SKU, current stock, minimum stock, price |
| `inventory_movements` | Stock-in/out audit records; references products and users |
| `suppliers` | Supplier contact information and ACTIVE/INACTIVE status |
| `orders` | Customer order, status, totals, creator, optional supplier reference |
| `order_items` | Product, quantity, captured unit price, and subtotal per order |
| `stockwise_settings` | Persistent global inventory defaults and reorder parameters |

Foreign keys protect movement, supplier, order, and product relationships.
Database constraints enforce unique identifiers, valid statuses, nonnegative
stock/prices, and positive movement and order-item quantities. Money is stored
using DECIMAL columns. V5 adds user token versions and dashboard/date
preferences to `app_users` and seeds the singleton inventory settings row.

## API endpoint summary

All routes below are under `/api`. Except for health, registration, and login,
the endpoints require a valid JWT.

| Feature | Routes |
| --- | --- |
| Health | `GET /health` |
| Authentication | `POST /auth/register`, `POST /auth/login`, `GET /auth/me` |
| Admin | `GET /admin/users` |
| Products | `GET /products`, `GET /products/{id}`, `GET /products/search?keyword=...`, `GET /products/category/{category}`, `POST /products`, `PUT /products/{id}`, `DELETE /products/{id}` |
| Inventory | `GET /inventory`, `GET /inventory/product/{productId}`, `GET /inventory/low-stock`, `GET /inventory/health`, `POST /inventory/stock-in`, `POST /inventory/stock-out` |
| Suppliers | `GET /suppliers`, `GET /suppliers/{id}`, `POST /suppliers`, `PUT /suppliers/{id}`, `DELETE /suppliers/{id}` |
| Orders | `GET /orders`, `GET /orders/{id}`, `GET /orders/customer/{customerEmail}`, `POST /orders`, `PUT /orders/{id}/status` |
| Intelligence | `GET /intelligence/stockout`, `GET /intelligence/reorders`, `GET /intelligence/overstock`, `GET /intelligence/dashboard` |
| Demand forecasting | `GET /forecasting/products`, `GET /forecasting/products/{productId}`, `GET /forecasting/demo/products`, `GET /forecasting/demo/products/{productId}` |
| Reports | `GET /reports/inventory-valuation`, `GET /reports/sales-orders`, `GET /reports/stock-movements`, `GET /reports/low-stock`, `GET /reports/suppliers` |
| Settings | `GET/PUT /settings/profile`, `POST /settings/password`, `GET/PUT /settings/preferences`, `GET/PUT /settings/inventory`, `GET /settings/users`, `PUT /settings/users/{id}/role` |

ADMIN and MANAGER can perform operational writes. STAFF can perform the
authorized warehouse stock-in/stock-out operations and has limited read access.
Reports, stock intelligence, and demand forecasting are read-only and
restricted to ADMIN and MANAGER; STAFF receives HTTP 403. Profile, password,
and preferences are self-service; inventory settings are ADMIN/MANAGER-only
and user role management is ADMIN-only. Password and role changes revoke
older JWTs. The health endpoint and auth registration/login are public.

## Configure local environment

The backend loads `Backend/.env` before Spring Boot starts. It is ignored by
Git. Set your existing local values for `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`,
and `JWT_SECRET` there; do not paste credentials into source files,
documentation, logs, or commits. System environment variables take precedence
over `.env`. If the file is absent, the application can still use system
environment variables.

`JWT_SECRET` must be a Base64-encoded key containing at least 32 bytes. For
initial administrator bootstrap only, set both `BOOTSTRAP_ADMIN_EMAIL` and
`BOOTSTRAP_ADMIN_PASSWORD` in the process environment; the bootstrap does
nothing when an ADMIN already exists. These optional bootstrap values are not
stored in the application source.

## Run locally

Ensure your existing MySQL server and `stockwise` database are available, then
start the Python forecasting service in a separate PowerShell terminal:

```powershell
cd "D:\class projects\myproject\DemandForecasting"
py -3 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe -m uvicorn app:app --host 127.0.0.1 --port 8001
```

In another PowerShell terminal, start the backend:

```powershell
cd "D:\class projects\myproject\Backend"
mvn spring-boot:run
```

In a third terminal, start the frontend:

```powershell
cd "D:\class projects\myproject\Frontend"
npm run dev
```

Open `http://localhost:5173`. Set `VITE_API_BASE_URL` in
`Frontend/.env.local` only if the backend is hosted at a different URL. Public
registration creates a STAFF account; use an existing ADMIN or MANAGER account
for write-operation demonstrations. The Python service binds only to loopback
and never connects to MySQL; keep it running while using Demand Forecasting.

## Run with Docker Compose

This setup runs the frontend, Spring Boot backend, and Python forecasting API.
It deliberately does not create a MySQL container or database volume: the
backend connects to your existing host MySQL database and `stockwise` schema.
Docker Desktop and that MySQL server must be running before startup.

Create the ignored project-root `.env` from the placeholder-only example if it
does not already exist:

```powershell
Copy-Item .env.example .env -NoClobber
```

Set `DOCKER_DB_URL` in the project-root `.env` to the same database URL used by
`Backend/.env`, replacing only the host's `localhost` with
`host.docker.internal`. Preserve the existing schema, port, and any URL
options. The Compose file requires this setting rather than silently falling
back to a new or different database. Keep `Backend/.env` unchanged; it supplies
the existing database username, password, and JWT secret to the backend
container and is excluded from the Docker build context. Do not put credentials
in the project-root `.env`.

Validate the Compose configuration without printing resolved environment
values, then build and start the services:

```powershell
docker compose --env-file .env config --quiet
docker compose --env-file .env up --build -d
docker compose --env-file .env ps
```

Open `http://localhost:5173`. The browser calls the backend at
`http://localhost:8080`; Compose routes backend-to-forecasting traffic through
the internal service name `forecasting:8001`. The Python service is not
published on a host port. Compose waits for forecasting and backend health
checks before starting their dependents.

Check the host-facing frontend and backend endpoints with
`curl.exe http://localhost:5173/` and
`curl.exe http://localhost:8080/api/health`. To check service-to-service
networking and inspect logs:

```powershell
docker compose --env-file .env exec backend wget -q -O - http://forecasting:8001/health
docker compose --env-file .env logs --tail=100 backend forecasting frontend
```

Demo Mode continues to use synthetic in-memory data; the forecasting
container has no database credentials. Real Mode uses the existing backend
order history. The Compose setup disables optional administrator bootstrap so
starting the app does not create a user. Backend startup retains the existing
Flyway behavior; ensure the configured URL is the existing database before
starting.

To stop or remove the application containers, use `docker compose stop` or
`docker compose down`. Do not use `docker compose down -v`; this setup has no
database volume, and the existing MySQL data is external to Compose.

Troubleshooting:

- If Compose reports `DOCKER_DB_URL` is missing, create/configure the
  project-root `.env` from `.env.example`.
- If the backend cannot connect to MySQL, confirm the host server is running,
  listening on a host interface reachable by Docker Desktop, and permits the
  Docker host connection. `host.docker.internal` is resolved from containers;
  do not use `localhost` for the host database inside the backend container.
- If Docker Desktop is stopped, start it and wait for the engine to become
  available before running Compose.
- Use `docker compose logs --tail=100 <service>` for startup or health-check
  failures. Services may remain unhealthy while the external database is
  unavailable.

## Testing and builds

Run the backend tests and package from the backend folder:

```powershell
cd "D:\class projects\myproject\Backend"
mvn clean test
mvn package
```

Build the frontend from its folder:

```powershell
cd "D:\class projects\myproject\Frontend"
npm run build
```

Backend tests cover authentication and permissions, product and supplier
validation, stock transactions, simultaneous stock deductions, order
rollback/cancellation, prediction calculations, empty inventory, and
configuration loading, report calculations and filters, settings persistence,
and password/role token revocation. Frontend tests cover CSV escaping,
formula-injection protection, and forecast chart-data formatting;
`npm run build` creates the production bundle.

Run the local forecasting service tests:

```powershell
cd "D:\class projects\myproject\DemandForecasting"
.\.venv\Scripts\python.exe -m unittest -v
```

The Python suite also checks reproducible synthetic generation, all three
demand patterns, Random Forest versus moving-average chronological evaluation,
and isolation from the real empty-history path. To use the UI demo, sign in as
ADMIN or MANAGER, open Demand Forecasting, and select **Demo Mode**. Demo Mode
requires at least five existing products and uses at most ten; it does not
populate or alter the product, order, inventory, or movement tables.

## Predictive formulas

Demand is derived from OUT/SALE movements in the configured rolling window.
Delivered-order quantities are included only when matching order-linked sale
movements do not already represent them; cancelled orders are excluded. The
default lookback is 90 days. History shorter than 14 days is flagged as
limited, and zero recorded demand produces no demand-based stockout estimate.

- `averageDailyDemand = observed demand units / observed days`
- `daysUntilStockout = currentStock / averageDailyDemand`
- Risk: CRITICAL through 3 days, HIGH through 7, MEDIUM through 14, then LOW.
- `safetyStock = ceil(averageDailyDemand * safetyStockDays)`
- `reorderPoint = ceil(averageDailyDemand * leadTimeDays) + safetyStock`
- Recommended quantity targets configured coverage plus safety stock, and is
  returned only when stock is at or below the reorder point.
- Overstock is inventory above the configured demand-coverage threshold.
  Products with stock and zero recorded demand are flagged for review.

Defaults are configured under `stockwise.intelligence.*` in
`Backend/src/main/resources/application.properties`. The current schema has
no supplier-specific lead-time field, so the configured default lead time is
used and identified as a fallback in responses. ADMIN and MANAGER can update
the default low-stock threshold, lead time, safety-stock days, and target
coverage from Settings. Reorder calculations and new-product defaults use
these persisted values; existing product minimum levels are not overwritten.

## Intelligent demand forecasting

`GET /api/forecasting/products` lists products for selection, and
`GET /api/forecasting/products/{productId}` returns weekly demand history,
forecasts, validation metrics, and an advisory stockout/reorder assessment.
All forecasting endpoints are limited to ADMIN and MANAGER. Spring Boot is
the only component that queries MySQL and sends aggregate weekly demand to
the local Python service.

Only `DELIVERED` order-item quantities are used. CANCELLED, PENDING,
CONFIRMED, and SHIPPED orders, inventory movements, and Stock In are excluded.
The available `order_date` is the order creation date, not a shipment or
delivery timestamp. Because demand is weekly, 7-day and 30-day values assume
uniform demand within each week.

The Python service builds a global Random Forest using lagged demand, rolling
averages, ISO-week calendar features, and product category.
It uses chronological validation and selects the model only if it improves
MAE and (when meaningful) WAPE over a four-week moving-average baseline. The
global model requires at least 52 target weeks, 3 products with 8 or more
non-zero weeks, and 200 product-week rows, plus adequate chronological
training and validation samples. Sparse products use the identified baseline
when at least 8 usable weeks and 4 non-zero demand weeks exist; otherwise no
forecast is returned. MAE, RMSE, and WAPE describe global holdout validation
and are unavailable when that evaluation cannot be performed.

Stockout dates and reorder quantities use forecast-derived demand and the
configured lead time, safety stock, and target coverage. Results are
advisory only: stock is never changed and no purchase order is created.

The page's **Demo Mode** is isolated from real demand. It requires at least
five existing catalog products and uses up to ten product IDs/categories only
to generate deterministic, in-memory 52-week stable, seasonal, and fluctuating
series (seed `2026`). The synthetic data is sent only to the same Random Forest
and four-week moving-average evaluation logic; validation is chronological,
and MAE/RMSE/WAPE are labelled `DEMO / SYNTHETIC DATA`. The eight lag-week
warm-up leaves 44 supervised target weeks from each 52-week series, with a
chronological validation tail. The live `/forecast` request continues to
receive only DELIVERED order history; zero delivered orders remain
`INSUFFICIENT_DATA`. Demo Mode never reads orders or stock movements, never
writes database data, and disables live-inventory stockout and reorder
estimates.

## Demo workflow and test-data recommendations

Use a non-production/demo database and clearly labelled sample records; do
not modify or delete existing production records.

1. Sign in as ADMIN or MANAGER and review the dashboard and product catalog.
2. Create a demo product and supplier, then record stock-in.
3. Create an order within available stock and show the server-calculated
   total, reduced stock, and SALE movement.
4. Cancel a separate PENDING order and verify stock restoration and the
   cancellation movement. Advance another order through CONFIRMED, SHIPPED,
   and DELIVERED.
5. Review inventory health/history and the Predictive Intelligence
   explanations using products with real historical sale records.
6. Sign in as STAFF and demonstrate that reads work while write actions are
   unavailable and write APIs reject the role.

Do not expect strong predictions from newly created products or a few
minutes of demo activity: limited history is explicitly identified. Avoid
using real customer or supplier personal details in a public presentation.

## Short project overview for a viva

“StockWise is a role-secured inventory and order management system built with
React, Spring Boot, and MySQL. It audits stock movements and uses database
transactions and product-row locks to prevent overselling. Its predictive
module calculates demand-based stockout, reorder, and overstock indicators
with visible formulas and confidence caveats rather than an opaque external
AI service.”

## Screenshots

No screenshots are included yet. Add genuine screenshots captured from the
running application here; use demo data and remove personal or sensitive
information before sharing.

## Future scope and known limitations

- A dashboard recent-activity feed is not implemented yet. Inventory history
  is available from the Inventory page.
- Supplier-specific lead times, paginated history, and scheduled alerts can
  improve inventory planning as the schema and requirements evolve.
- The frontend stores its short-lived bearer token in `sessionStorage`.
  JavaScript can access it; a production deployment should assess HttpOnly
  cookies with CSRF protection, login rate limiting, and production CORS
  configuration.

See [Backend/README.md](Backend/README.md) and
[Frontend/README.md](Frontend/README.md) for component-specific instructions.
