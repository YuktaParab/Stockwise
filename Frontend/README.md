# StockWise Frontend

React, Vite, Axios, React Router, and Recharts frontend for StockWise. It provides
registration and login, protected routes, current-user verification, role
display, and logout. Products, Inventory, Suppliers, Orders, and Predictive
Intelligence, Reports, and Settings use the authenticated backend API. ADMIN and MANAGER receive
write controls where applicable; STAFF is read-only. The intelligence page
is read-only for every role and presents risk summaries, predictions, reorder
recommendations, and overstock details with formula explanations. Its
responsive risk bars are CSS-based and need no chart dependency.

## Run locally

```powershell
cd "D:\class projects\myproject\Frontend"
npm run dev
```

Start the backend first and open `http://localhost:5173`. The frontend expects
the API at `http://localhost:8080` by default. To use another API URL, create
`Frontend/.env.local` with:

```text
VITE_API_BASE_URL=http://localhost:8080
```

Install dependencies with `npm install` and create a production build with
`npm run build`. The project-level `.npmrc` directs npm's package cache to
`D:\Development\npm-cache`.

The frontend stores the 15-minute JWT in browser `sessionStorage`, so it is
cleared when the tab session ends. This is more limited than persistent
`localStorage`, but JavaScript can still read the token; an XSS vulnerability
could expose it. A production deployment should evaluate secure HttpOnly
cookies with CSRF protection and a token refresh strategy.

Public registration creates STAFF accounts only. Route protection improves navigation but is not the security boundary: the
backend validates tokens and enforces user roles on each protected API
request. STAFF can view and search products and inventory; only ADMIN and
MANAGER see product management and stock operation controls. Product stock
quantities are changed through the Inventory page to preserve movement
history.

## Routes and current scope

- `/login` and `/register`: authentication.
- `/dashboard`: backend health and inventory health summary.
- `/products`: catalog search, filters, and role-limited product operations.
- `/inventory`: stock operations, health, low-stock alerts, and movement
  history.
- `/suppliers`: supplier list and ADMIN/MANAGER CRUD.
- `/orders`: order list, creation, details, status updates, and cancellation.
- `/intelligence`: read-only stockout, reorder, and overstock analysis.
- `/reports`: database-backed valuation, order, stock-movement, low-stock, and
  supplier reports with date/product/type filters and CSV export. Charts are
  responsive and use API response data.
- `/settings`: self-service profile/password/preferences, inventory
  configuration for ADMIN/MANAGER, and role management for ADMIN.

Currency display is fixed to INR. The selected date format affects order,
movement, and report dates; dashboard health visibility preferences persist
per user. Password changes require signing in again. Account
activation/deactivation is not shown because the current user schema has no
activation field. The dashboard's recent-activity feed is not implemented;
use Inventory for saved movement history.

## Verification

Create the production frontend bundle with:

```powershell
npm run build
```

Run focused frontend utility tests with:

```powershell
npm test
```

These tests verify CSV quoting, empty values, and formula-like text handling.
Manual route checks should use a demo account and a non-production database.
