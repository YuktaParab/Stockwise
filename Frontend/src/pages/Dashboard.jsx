import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import apiClient from '../api/client.js';
import MetricCard from '../components/MetricCard.jsx';
import Sidebar from '../components/Sidebar.jsx';
import UserMenu from '../components/UserMenu.jsx';
import { formatDateDisplay } from '../utils/dateFormat.js';
import '../styles/dashboard.css';
import '../styles/inventory.css';

const metrics = [
  { label: 'Total Products', icon: '▦', accent: 'green', key: 'totalProducts' },
  { label: 'Healthy', icon: '✓', accent: 'blue', key: 'healthyProducts' },
  { label: 'Warning', icon: '!', accent: 'amber', key: 'warningProducts' },
  { label: 'Critical', icon: '!', accent: 'rose', key: 'criticalProducts' },
  { label: 'Low-stock Products', icon: '↓', accent: 'red', key: 'lowStockProducts' },
];

const staffMetrics = [
  { label: 'Products available', icon: '▦', accent: 'green', key: 'totalProducts' },
  { label: 'Units in stock', icon: '#', accent: 'blue', key: 'totalUnits' },
  { label: 'Low-stock products', icon: '!', accent: 'red', key: 'lowStockProducts' },
];

function StaffDashboardPanels({
  inventoryHealth,
  inventoryUnavailable,
  movements,
  movementsError,
  movementsLoading,
  orders,
  ordersError,
  ordersLoading,
  dateDisplayFormat,
}) {
  const products = inventoryHealth?.products || [];

  return (
    <section className="dashboard-panels staff-dashboard-panels">
      <article className="panel staff-inventory-panel">
        <div className="panel-heading">
          <div>
            <h2>Current inventory</h2>
            <p>Available quantities and stock alerts across your products.</p>
          </div>
          <Link className="empty-state-link" to="/inventory">Open inventory</Link>
        </div>
        {inventoryUnavailable ? (
          <div className="staff-panel-state staff-panel-state--error" role="alert">
            Inventory quantities could not be loaded.
          </div>
        ) : !inventoryHealth ? (
          <div className="staff-panel-state" role="status">
            <span className="loading-spinner" /> Loading current inventory…
          </div>
        ) : products.length === 0 ? (
          <div className="staff-panel-state">No products are available yet.</div>
        ) : (
          <div className="inventory-table-wrap">
            <table className="inventory-table">
              <thead>
                <tr>
                  <th scope="col">Product</th>
                  <th scope="col">SKU</th>
                  <th scope="col">Available</th>
                  <th scope="col">Minimum</th>
                  <th scope="col">Stock status</th>
                </tr>
              </thead>
              <tbody>
                {products.map((product) => (
                  <tr key={product.productId}>
                    <td className="inventory-product-name">{product.productName}</td>
                    <td><span className="sku-badge">{product.sku}</span></td>
                    <td className="inventory-quantity">{product.currentStock}</td>
                    <td>{product.minimumStockLevel}</td>
                    <td>
                      <span className={`health-badge health-badge--${product.healthStatus.toLowerCase()}`}>
                        {product.healthStatus}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </article>

      <article className="panel staff-movements-panel">
        <div className="panel-heading">
          <div>
            <h2>Your recent movements</h2>
            <p>Only stock activity recorded under your account.</p>
          </div>
        </div>
        {movementsError ? (
          <div className="staff-panel-state staff-panel-state--error" role="alert">{movementsError}</div>
        ) : movementsLoading ? (
          <div className="staff-panel-state" role="status">
            <span className="loading-spinner" /> Loading your movements…
          </div>
        ) : movements.length === 0 ? (
          <div className="staff-panel-state">
            No movements recorded yet. Stock operations you submit will appear here.
          </div>
        ) : (
          <div className="inventory-table-wrap">
            <table className="inventory-table">
              <thead>
                <tr>
                  <th scope="col">Date</th>
                  <th scope="col">Product</th>
                  <th scope="col">Type</th>
                  <th scope="col">Quantity</th>
                  <th scope="col">Reason</th>
                </tr>
              </thead>
              <tbody>
                {movements.map((movement) => (
                  <tr key={movement.id}>
                    <td>{formatDateDisplay(movement.createdAt, dateDisplayFormat, true)}</td>
                    <td className="inventory-product-name">{movement.productName}</td>
                    <td>
                      <span className={`movement-type movement-type--${movement.movementType.toLowerCase()}`}>
                        {movement.movementType}
                      </span>
                    </td>
                    <td className="inventory-quantity">{movement.quantity}</td>
                    <td>{movement.reason}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <div className="staff-panel-footer">
          <Link className="empty-state-link" to="/inventory">View inventory history</Link>
        </div>
      </article>

      <article className="panel staff-orders-panel">
        <div className="panel-heading">
          <div>
            <h2>Recent warehouse orders</h2>
            <p>Order status and item counts for picking and dispatch.</p>
          </div>
        </div>
        {ordersError ? (
          <div className="staff-panel-state staff-panel-state--error" role="alert">{ordersError}</div>
        ) : ordersLoading ? (
          <div className="staff-panel-state" role="status">
            <span className="loading-spinner" /> Loading orders…
          </div>
        ) : orders.length === 0 ? (
          <div className="staff-panel-state">No orders are available.</div>
        ) : (
          <div className="inventory-table-wrap">
            <table className="inventory-table">
              <thead>
                <tr>
                  <th scope="col">Order</th>
                  <th scope="col">Customer</th>
                  <th scope="col">Date</th>
                  <th scope="col">Items</th>
                  <th scope="col">Status</th>
                </tr>
              </thead>
              <tbody>
                {orders.slice(0, 5).map((order) => (
                  <tr key={order.id}>
                    <td className="inventory-product-name">{order.orderNumber}</td>
                    <td>{order.customerName}</td>
                    <td>{formatDateDisplay(order.orderDate, dateDisplayFormat)}</td>
                    <td>{order.items.length}</td>
                    <td>
                      <span className="staff-order-status">{order.status}</span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <div className="staff-panel-footer">
          <Link className="empty-state-link" to="/orders">View all orders</Link>
        </div>
      </article>
    </section>
  );
}

function Dashboard() {
  const { user, preferences, preferencesError } = useAuth();
  const [connection, setConnection] = useState({
    state: 'loading',
    message: 'Checking backend connection',
  });
  const [inventoryHealth, setInventoryHealth] = useState(null);
  const [inventoryUnavailable, setInventoryUnavailable] = useState(false);
  const [recentMovements, setRecentMovements] = useState([]);
  const [recentMovementsLoading, setRecentMovementsLoading] = useState(user.role !== 'STAFF');
  const [recentMovementsError, setRecentMovementsError] = useState('');
  const [staffMovements, setStaffMovements] = useState([]);
  const [staffMovementsLoading, setStaffMovementsLoading] = useState(user.role === 'STAFF');
  const [staffMovementsError, setStaffMovementsError] = useState('');
  const [staffOrders, setStaffOrders] = useState([]);
  const [staffOrdersLoading, setStaffOrdersLoading] = useState(user.role === 'STAFF');
  const [staffOrdersError, setStaffOrdersError] = useState('');

  useEffect(() => {
    const controller = new AbortController();

    apiClient
      .get('/api/health', { signal: controller.signal })
      .then(({ data }) => {
        if (data?.status !== 'UP' || data?.application !== 'StockWise') {
          setConnection({
            state: 'error',
            message: 'Backend returned an unexpected health response',
          });
          return;
        }

        setConnection({ state: 'connected', message: 'Backend connected' });
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setConnection({
            state: 'error',
            message: 'Backend unavailable — start the API on port 8080',
          });
        }
      });

    apiClient
      .get('/api/inventory/health', { signal: controller.signal })
      .then(({ data }) => {
        setInventoryHealth(data);
        setInventoryUnavailable(false);
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setInventoryUnavailable(true);
        }
      });

    return () => controller.abort();
  }, []);

  useEffect(() => {
    if (user.role !== 'STAFF') {
      const controller = new AbortController();
      setRecentMovementsLoading(true);
      setRecentMovementsError('');
      apiClient
        .get('/api/inventory', { signal: controller.signal })
        .then(({ data }) => setRecentMovements(data))
        .catch((error) => {
          if (!controller.signal.aborted) {
            setRecentMovementsError(
              error.response?.data?.detail || 'Recent inventory movements could not be loaded.',
            );
          }
        })
        .finally(() => {
          if (!controller.signal.aborted) setRecentMovementsLoading(false);
        });

      return () => controller.abort();
    }

    const controller = new AbortController();
    setStaffMovementsLoading(true);
    setStaffMovementsError('');
    apiClient
      .get('/api/inventory/my-recent-movements', { signal: controller.signal })
      .then(({ data }) => setStaffMovements(data))
      .catch((error) => {
        if (!controller.signal.aborted) {
          setStaffMovementsError(
            error.response?.data?.detail || 'Your recent inventory movements could not be loaded.',
          );
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setStaffMovementsLoading(false);
      });

    setStaffOrdersLoading(true);
    setStaffOrdersError('');
    apiClient
      .get('/api/orders', { signal: controller.signal })
      .then(({ data }) => setStaffOrders(data))
      .catch((error) => {
        if (!controller.signal.aborted) {
          setStaffOrdersError(error.response?.data?.detail || 'Warehouse orders could not be loaded.');
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setStaffOrdersLoading(false);
      });

    return () => controller.abort();
  }, [user.role]);

  const staffMetricValues = {
    totalProducts: inventoryHealth?.totalProducts,
    totalUnits: inventoryHealth?.products?.reduce(
      (total, product) => total + product.currentStock,
      0,
    ),
    lowStockProducts: inventoryHealth?.lowStockProducts,
  };

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content" id="dashboard">
        <header className="topbar">
          <div className="breadcrumb">
            <span>Workspace</span>
            <span className="breadcrumb-divider">/</span>
            <strong>Dashboard</strong>
          </div>
          <div
            className={`connection-status connection-status--${connection.state}`}
            role="status"
            aria-live="polite"
          >
            <span className="connection-indicator" />
            {connection.message}
          </div>
          <UserMenu />
        </header>

        <div className="dashboard-content">
          <section className="welcome-section">
            <div>
              <p className="eyebrow">OVERVIEW</p>
              <h1>Welcome back, {user.fullName}.</h1>
              <p className="welcome-description">
                {user.role === 'STAFF'
                  ? 'Your daily view of available stock, your recent movements, and warehouse orders.'
                  : "Here's your inventory health at a glance, based on your saved product and stock records."}
              </p>
            </div>
            <div className="date-chip">
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.7"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <rect x="3" y="5" width="18" height="16" rx="2" />
                <path d="M16 3v4M8 3v4M3 10h18" />
              </svg>
              {user.role === 'STAFF' ? 'Warehouse overview' : 'Live inventory'}
            </div>
          </section>

          {preferences.showHealthCards && (
            <section className="metrics-grid" aria-label="Inventory summary">
              {(user.role === 'STAFF' ? staffMetrics : metrics).map((metric) => (
                <MetricCard
                  key={metric.label}
                  {...metric}
                  value={user.role === 'STAFF'
                    ? staffMetricValues[metric.key]
                    : inventoryHealth?.[metric.key]}
                  isUnavailable={inventoryUnavailable}
                  isLoading={!inventoryHealth && !inventoryUnavailable}
                />
              ))}
            </section>
          )}

          {preferencesError && (
            <div className="preferences-warning" role="status">
              {preferencesError}
            </div>
          )}

          {user.role === 'STAFF' ? (
            <StaffDashboardPanels
              inventoryHealth={inventoryHealth}
              inventoryUnavailable={inventoryUnavailable}
              movements={staffMovements}
              movementsError={staffMovementsError}
              movementsLoading={staffMovementsLoading}
              orders={staffOrders}
              ordersError={staffOrdersError}
              ordersLoading={staffOrdersLoading}
              dateDisplayFormat={preferences.dateDisplayFormat}
            />
          ) : (
          <section className="dashboard-panels">
            <article className="panel activity-panel">
              <div className="panel-heading">
                <div>
                  <h2>Recent stock movements</h2>
                  <p>Latest inventory changes recorded in your workspace.</p>
                </div>
                <span className="panel-heading-icon" aria-hidden="true">
                  ↗
                </span>
              </div>
              {recentMovementsError ? (
                <div className="staff-panel-state staff-panel-state--error" role="alert">{recentMovementsError}</div>
              ) : recentMovementsLoading ? (
                <div className="staff-panel-state" role="status"><span className="loading-spinner" /> Loading recent movements…</div>
              ) : recentMovements.length === 0 ? (
                <div className="empty-state">
                  <strong>No stock movements yet</strong>
                  <span>Recorded inventory activity will appear here.</span>
                  <Link className="empty-state-link" to="/inventory">Open inventory history</Link>
                </div>
              ) : (
                <div className="inventory-table-wrap">
                  <table className="inventory-table">
                    <thead><tr><th scope="col">Date</th><th scope="col">Product</th><th scope="col">Type</th><th scope="col">Quantity</th><th scope="col">Reason</th></tr></thead>
                    <tbody>
                      {recentMovements.slice(0, 5).map((movement) => (
                        <tr key={movement.id}>
                          <td>{formatDateDisplay(movement.createdAt, preferences.dateDisplayFormat, true)}</td>
                          <td className="inventory-product-name">{movement.productName}</td>
                          <td><span className={`movement-type movement-type--${movement.movementType.toLowerCase()}`}>{movement.movementType}</span></td>
                          <td className="inventory-quantity">{movement.quantity}</td>
                          <td>{movement.reason}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
              <div className="staff-panel-footer"><Link className="empty-state-link" to="/inventory">View inventory history</Link></div>
            </article>

            {preferences.showHealthDistribution && (
            <article className="panel inventory-panel">
              <div className="panel-heading">
                <div>
                  <h2>Inventory overview</h2>
                  <p>Stock levels across your products.</p>
                </div>
                <span className="overview-period">Live health</span>
              </div>
              {inventoryHealth ? (
                <div className="health-distribution">
                  {[
                    ['Healthy', inventoryHealth.healthyProducts, 'healthy'],
                    ['Warning', inventoryHealth.warningProducts, 'warning'],
                    ['Critical', inventoryHealth.criticalProducts, 'critical'],
                  ].map(([label, count, status]) => {
                    const percentage = inventoryHealth.totalProducts
                      ? (count / inventoryHealth.totalProducts) * 100
                      : 0;
                    return (
                      <div className="health-distribution-row" key={status}>
                        <div className="health-distribution-label">
                          <span>{label}</span>
                          <strong>{count}</strong>
                        </div>
                        <div
                          className="health-distribution-track"
                          role="img"
                          aria-label={`${label}: ${count} products`}
                        >
                          <span
                            className={`health-distribution-fill health-distribution-fill--${status}`}
                            style={{ width: `${percentage}%` }}
                          />
                        </div>
                      </div>
                    );
                  })}
                  <p>
                    Low-stock products: <strong>{inventoryHealth.lowStockProducts}</strong>
                  </p>
                </div>
              ) : inventoryUnavailable ? (
                <div className="inventory-overview-message" role="status">
                  Inventory health is unavailable. Try refreshing after checking
                  the backend connection.
                </div>
              ) : (
                <div className="inventory-overview-message" role="status">
                  <span className="loading-spinner" />
                  Loading inventory health…
                </div>
              )}
            </article>
            )}

            <article className="panel low-stock-alerts-panel">
              <div className="panel-heading">
                <div>
                  <h2>Low-stock alerts</h2>
                  <p>Products that need a stock-level review.</p>
                </div>
                <Link className="empty-state-link" to="/inventory">View inventory</Link>
              </div>
              {inventoryUnavailable ? (
                <div className="staff-panel-state staff-panel-state--error" role="alert">Low-stock alerts could not be loaded.</div>
              ) : !inventoryHealth ? (
                <div className="staff-panel-state" role="status"><span className="loading-spinner" /> Checking stock levels…</div>
              ) : (
                <div className="low-stock-alert-list">
                  {(inventoryHealth.products || [])
                    .filter((product) => product.healthStatus !== 'HEALTHY')
                    .slice(0, 5)
                    .map((product) => (
                      <div className="low-stock-alert-row" key={product.productId}>
                        <span className={`low-stock-alert-icon low-stock-alert-icon--${product.healthStatus.toLowerCase()}`}>!</span>
                        <span className="low-stock-alert-product"><strong>{product.productName}</strong><small>{product.sku}</small></span>
                        <span className="low-stock-alert-quantity">{product.currentStock}<small> / min. {product.minimumStockLevel}</small></span>
                        <span className={`health-badge health-badge--${product.healthStatus.toLowerCase()}`}>{product.healthStatus}</span>
                      </div>
                    ))}
                  {inventoryHealth.products?.length === 0 && (
                    <div className="staff-panel-state">No products are available to check yet.</div>
                  )}
                  {inventoryHealth.products?.length > 0 && inventoryHealth.products.every((product) => product.healthStatus === 'HEALTHY') && (
                    <div className="staff-panel-state">All tracked products are within healthy stock levels.</div>
                  )}
                </div>
              )}
            </article>
          </section>
          )}

          <footer className="dashboard-footer">
            <span>StockWise</span>
            <span>Smart inventory starts with a clear picture.</span>
          </footer>
        </div>
      </main>
    </div>
  );
}

export default Dashboard;
