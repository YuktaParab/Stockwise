import { useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext.jsx';
import apiClient from '../api/client.js';
import Sidebar from '../components/Sidebar.jsx';
import UserMenu from '../components/UserMenu.jsx';
import { formatDateDisplay } from '../utils/dateFormat.js';
import '../styles/dashboard.css';
import '../styles/products.css';
import '../styles/inventory.css';

const stockReasons = {
  IN: ['PURCHASE', 'RETURN', 'CORRECTION'],
  OUT: ['SALE', 'DAMAGE', 'EXPIRED', 'CORRECTION'],
};

function getErrorMessage(error, fallback) {
  return error.response?.data?.detail || fallback;
}

function HealthBadge({ status }) {
  return <span className={`health-badge health-badge--${status.toLowerCase()}`}>{status}</span>;
}

function SummaryCard({ label, value, accent }) {
  return (
    <article className={`inventory-summary-card inventory-summary-card--${accent}`}>
      <span>{label}</span>
      <strong>{value}</strong>
    </article>
  );
}

function StockOperationModal({ operation, products, onClose, onSubmit }) {
  const [form, setForm] = useState({
    productId: operation.productId || products[0]?.productId || '',
    quantity: '',
    reason: stockReasons[operation.type][0],
    notes: '',
  });
  const [error, setError] = useState('');
  const [isSaving, setIsSaving] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setError('');
    setIsSaving(true);

    try {
      await onSubmit({
        productId: Number(form.productId),
        quantity: Number(form.quantity),
        reason: form.reason,
        notes: form.notes.trim() || null,
      });
    } catch (requestError) {
      setError(getErrorMessage(requestError, 'The stock operation could not be completed.'));
    } finally {
      setIsSaving(false);
    }
  }

  const isStockIn = operation.type === 'IN';

  return (
    <div className="modal-backdrop">
      <section
        className="product-modal inventory-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="stock-modal-title"
      >
        <div className="product-modal-header">
          <div>
            <p className="product-eyebrow">INVENTORY MOVEMENT</p>
            <h2 id="stock-modal-title">{isStockIn ? 'Record stock-in' : 'Record stock-out'}</h2>
          </div>
          <button
            className="modal-close-button"
            type="button"
            onClick={onClose}
            aria-label="Close stock form"
            disabled={isSaving}
          >
            ×
          </button>
        </div>

        <form className="product-form" onSubmit={handleSubmit}>
          {error && (
            <div className="product-feedback product-feedback--error" role="alert">
              {error}
            </div>
          )}

          <div className="product-form-grid">
            <label className="product-field product-field--wide">
              <span>Product <b aria-hidden="true">*</b></span>
              <select
                value={form.productId}
                onChange={(event) => setForm((current) => ({ ...current, productId: event.target.value }))}
                required
              >
                {products.map((product) => (
                  <option key={product.productId} value={product.productId}>
                    {product.productName} ({product.sku})
                  </option>
                ))}
              </select>
            </label>

            <label className="product-field">
              <span>Quantity <b aria-hidden="true">*</b></span>
              <input
                type="number"
                min="1"
                step="1"
                value={form.quantity}
                onChange={(event) => setForm((current) => ({ ...current, quantity: event.target.value }))}
                required
              />
            </label>

            <label className="product-field">
              <span>Reason <b aria-hidden="true">*</b></span>
              <select
                value={form.reason}
                onChange={(event) => setForm((current) => ({ ...current, reason: event.target.value }))}
                required
              >
                {stockReasons[operation.type].map((reason) => (
                  <option key={reason} value={reason}>{reason}</option>
                ))}
              </select>
            </label>

            <label className="product-field product-field--wide">
              <span>Notes <small>Optional</small></span>
              <textarea
                value={form.notes}
                onChange={(event) => setForm((current) => ({ ...current, notes: event.target.value }))}
                maxLength={1000}
                rows={3}
              />
            </label>
          </div>

          <div className="product-modal-actions">
            <button className="product-secondary-button" type="button" onClick={onClose} disabled={isSaving}>
              Cancel
            </button>
            <button className="product-primary-button" type="submit" disabled={isSaving || products.length === 0}>
              {isSaving ? 'Saving…' : isStockIn ? 'Record stock-in' : 'Record stock-out'}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}

function InventoryPage() {
  const { user, preferences } = useAuth();
  const canRecordStockMovements = ['ADMIN', 'MANAGER', 'STAFF'].includes(user.role);
  const [health, setHealth] = useState(null);
  const [lowStock, setLowStock] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [isLoading, setIsLoading] = useState(true);
  const [movements, setMovements] = useState([]);
  const [historyFilter, setHistoryFilter] = useState('all');
  const [historyError, setHistoryError] = useState('');
  const [isHistoryLoading, setIsHistoryLoading] = useState(true);
  const [refreshVersion, setRefreshVersion] = useState(0);
  const [feedback, setFeedback] = useState(null);
  const [operation, setOperation] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    setIsLoading(true);
    setLoadError('');

    Promise.all([
      apiClient.get('/api/inventory/health', { signal: controller.signal }),
      apiClient.get('/api/inventory/low-stock', { signal: controller.signal }),
    ])
      .then(([healthResponse, lowStockResponse]) => {
        setHealth(healthResponse.data);
        setLowStock(lowStockResponse.data);
      })
      .catch((error) => {
        if (!controller.signal.aborted) {
          setLoadError(getErrorMessage(error, 'Inventory data could not be loaded.'));
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      });

    return () => controller.abort();
  }, [refreshVersion]);

  useEffect(() => {
    const controller = new AbortController();
    setIsHistoryLoading(true);
    setHistoryError('');
    const url = user.role === 'STAFF'
      ? '/api/inventory/my-recent-movements'
      : historyFilter === 'all'
        ? '/api/inventory'
        : `/api/inventory/product/${historyFilter}`;

    apiClient
      .get(url, { signal: controller.signal })
      .then(({ data }) => setMovements(data))
      .catch((error) => {
        if (!controller.signal.aborted) {
          setMovements([]);
          setHistoryError(getErrorMessage(error, 'Movement history could not be loaded.'));
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setIsHistoryLoading(false);
        }
      });

    return () => controller.abort();
  }, [historyFilter, refreshVersion, user.role]);

  async function submitStockOperation(payload) {
    const endpoint = operation.type === 'IN' ? 'stock-in' : 'stock-out';
    const response = await apiClient.post(`/api/inventory/${endpoint}`, payload);
    const productName = response.data.productName;
    setFeedback({
      type: 'success',
      message: `${operation.type === 'IN' ? 'Stock-in' : 'Stock-out'} recorded for ${productName}.`,
    });
    setRefreshVersion((version) => version + 1);
    setOperation(null);
  }

  function formatDate(value) {
    return formatDateDisplay(value, preferences.dateDisplayFormat, true);
  }

  const products = health?.products || [];

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content" id="inventory">
        <header className="topbar">
          <div className="breadcrumb">
            <span>Workspace</span>
            <span className="breadcrumb-divider">/</span>
            <strong>Inventory</strong>
          </div>
          <UserMenu />
        </header>

        <div className="inventory-content">
          <section className="products-heading inventory-heading">
            <div>
              <p className="product-eyebrow">STOCK CONTROL</p>
              <h1>Inventory</h1>
              <p className="products-description">
                Track stock levels, review movement history, and respond to low-stock alerts.
              </p>
            </div>
            {canRecordStockMovements && (
              <div className="inventory-heading-actions">
                <button
                  className="product-secondary-button"
                  type="button"
                  onClick={() => setOperation({ type: 'OUT' })}
                  disabled={isLoading || products.length === 0}
                >
                  Stock out
                </button>
                <button
                  className="product-primary-button"
                  type="button"
                  onClick={() => setOperation({ type: 'IN' })}
                  disabled={isLoading || products.length === 0}
                >
                  <span aria-hidden="true">+</span>
                  Stock in
                </button>
              </div>
            )}
          </section>

          {feedback && (
            <div
              className={`product-feedback product-feedback--${feedback.type}`}
              role="status"
              aria-live="polite"
            >
              {feedback.message}
              <button type="button" aria-label="Dismiss message" onClick={() => setFeedback(null)}>×</button>
            </div>
          )}

          {loadError ? (
            <div className="products-state products-state--error" role="alert">
              <strong>Couldn&apos;t load inventory</strong>
              <p>{loadError}</p>
              <button
                className="product-secondary-button"
                type="button"
                onClick={() => setRefreshVersion((version) => version + 1)}
              >
                Try again
              </button>
            </div>
          ) : isLoading ? (
            <div className="inventory-loading" role="status">
              <span className="loading-spinner" />
              Loading inventory data…
            </div>
          ) : (
            <>
              <section className="inventory-summary-grid" aria-label="Inventory health summary">
                <SummaryCard label="Total products" value={health.totalProducts} accent="green" />
                <SummaryCard label="Healthy" value={health.healthyProducts} accent="healthy" />
                <SummaryCard label="Warning" value={health.warningProducts} accent="warning" />
                <SummaryCard label="Critical" value={health.criticalProducts} accent="critical" />
                <SummaryCard label="Low-stock products" value={health.lowStockProducts} accent="low" />
              </section>

              <section className="inventory-panel" aria-label="Current inventory">
                <div className="inventory-panel-heading">
                  <div>
                    <h2>Current stock</h2>
                    <p>Health is classified using each product&apos;s minimum stock level.</p>
                  </div>
                </div>
                {products.length === 0 ? (
                  <div className="products-state">
                    <span className="products-empty-icon" aria-hidden="true">▦</span>
                    <strong>No products yet</strong>
                    <p>Add products first; they will appear here with zero stock.</p>
                  </div>
                ) : (
                  <div className="inventory-table-wrap">
                    <table className="inventory-table">
                      <thead>
                        <tr>
                          <th scope="col">Product</th>
                          <th scope="col">SKU</th>
                          <th scope="col">Current stock</th>
                          <th scope="col">Minimum level</th>
                          <th scope="col">Health</th>
                          <th scope="col">Explanation</th>
                          {canRecordStockMovements && <th scope="col">Actions</th>}
                        </tr>
                      </thead>
                      <tbody>
                        {products.map((product) => (
                          <tr key={product.productId}>
                            <td className="inventory-product-name">{product.productName}</td>
                            <td><span className="sku-badge">{product.sku}</span></td>
                            <td className="inventory-quantity">{product.currentStock}</td>
                            <td>{product.minimumStockLevel}</td>
                            <td><HealthBadge status={product.healthStatus} /></td>
                            <td className="inventory-explanation">{product.explanation}</td>
                            {canRecordStockMovements && (
                              <td>
                                <div className="inventory-row-actions">
                                  <button
                                    type="button"
                                    onClick={() => setOperation({ type: 'IN', productId: product.productId })}
                                  >
                                    In
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => setOperation({ type: 'OUT', productId: product.productId })}
                                  >
                                    Out
                                  </button>
                                </div>
                              </td>
                            )}
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </section>

              <section className="inventory-panel low-stock-panel" aria-label="Low-stock alerts">
                <div className="inventory-panel-heading">
                  <div>
                    <h2>Low-stock alerts</h2>
                    <p>{lowStock.message}</p>
                  </div>
                  <strong className="low-stock-count">{lowStock.lowStockCount}</strong>
                </div>
                {lowStock.products.length > 0 && (
                  <div className="low-stock-list">
                    {lowStock.products.map((product) => (
                      <div className="low-stock-item" key={product.productId}>
                        <span className="low-stock-alert-icon" aria-hidden="true">!</span>
                        <div>
                          <strong>{product.productName}</strong>
                          <span>{product.sku} · {product.currentStock} in stock · minimum {product.minimumStockLevel}</span>
                        </div>
                        <HealthBadge status={product.healthStatus} />
                      </div>
                    ))}
                  </div>
                )}
              </section>

              <section
                className="inventory-panel movement-panel"
                aria-label={user.role === 'STAFF' ? 'Your recent movements' : 'Movement history'}
              >
                <div className="inventory-panel-heading movement-heading">
                  <div>
                    <h2>{user.role === 'STAFF' ? 'Your recent movements' : 'Movement history'}</h2>
                    <p>
                      {user.role === 'STAFF'
                        ? 'Latest stock changes recorded under your account.'
                        : 'Stock changes are recorded with their before and after quantities.'}
                    </p>
                  </div>
                  {user.role !== 'STAFF' && (
                    <label className="history-filter">
                      <span className="visually-hidden">Filter movement history by product</span>
                      <select value={historyFilter} onChange={(event) => setHistoryFilter(event.target.value)}>
                        <option value="all">All products</option>
                        {products.map((product) => (
                          <option key={product.productId} value={product.productId}>
                            {product.productName}
                          </option>
                        ))}
                      </select>
                    </label>
                  )}
                </div>
                {historyError ? (
                  <div className="products-state products-state--error" role="alert">
                    <strong>Couldn&apos;t load movement history</strong>
                    <p>{historyError}</p>
                  </div>
                ) : isHistoryLoading ? (
                  <div className="inventory-loading" role="status">
                    <span className="loading-spinner" />
                    Loading movement history…
                  </div>
                ) : movements.length === 0 ? (
                  <div className="products-state">
                    <strong>No movements recorded yet</strong>
                    <p>Stock-in and stock-out activity will appear here.</p>
                  </div>
                ) : (
                  <div className="inventory-table-wrap">
                    <table className="inventory-table movement-table">
                      <thead>
                        <tr>
                          <th scope="col">Date</th>
                          <th scope="col">Product</th>
                          <th scope="col">Type</th>
                          <th scope="col">Quantity</th>
                          <th scope="col">Reason</th>
                          <th scope="col">Stock change</th>
                          <th scope="col">Performed by</th>
                          <th scope="col">Notes</th>
                        </tr>
                      </thead>
                      <tbody>
                        {movements.map((movement) => (
                          <tr key={movement.id}>
                            <td>{formatDate(movement.createdAt)}</td>
                            <td>
                              <span className="inventory-product-name">{movement.productName}</span>
                              <span className="history-sku">{movement.sku}</span>
                            </td>
                            <td>
                              <span className={`movement-type movement-type--${movement.movementType.toLowerCase()}`}>
                                {movement.movementType}
                              </span>
                            </td>
                            <td className="inventory-quantity">{movement.quantity}</td>
                            <td>{movement.reason}</td>
                            <td className="stock-change">
                              {movement.stockBefore} <span aria-hidden="true">→</span> {movement.stockAfter}
                            </td>
                            <td>{movement.performedBy}</td>
                            <td>{movement.notes || '—'}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </section>
            </>
          )}
        </div>
      </main>

      {operation && (
        <StockOperationModal
          operation={operation}
          products={products}
          onClose={() => setOperation(null)}
          onSubmit={submitStockOperation}
        />
      )}
    </div>
  );
}

export default InventoryPage;
