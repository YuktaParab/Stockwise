import { useEffect, useMemo, useState } from 'react';
import { useAuth } from '../auth/AuthContext.jsx';
import apiClient from '../api/client.js';
import Sidebar from '../components/Sidebar.jsx';
import UserMenu from '../components/UserMenu.jsx';
import { formatDateDisplay } from '../utils/dateFormat.js';
import '../styles/day-five.css';

const statuses = ['PENDING', 'CONFIRMED', 'SHIPPED', 'DELIVERED', 'CANCELLED'];

function formatCurrency(value) {
  return Number(value || 0).toLocaleString('en-IN', { style: 'currency', currency: 'INR' });
}

function OrderForm({ onClose, onCreated, products, suppliers, refreshInventory }) {
  const [form, setForm] = useState({
    customerName: '',
    customerEmail: '',
    customerPhone: '',
    supplierId: '',
    notes: '',
    items: [{ productId: '', quantity: '1' }],
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const total = form.items.reduce((sum, item) => {
    const product = products.find((candidate) => String(candidate.id) === item.productId);
    return sum + (product ? Number(product.unitPrice) * Math.max(0, Number(item.quantity) || 0) : 0);
  }, 0);

  function updateItem(index, field, value) {
    setForm((current) => ({
      ...current,
      items: current.items.map((item, itemIndex) => itemIndex === index ? { ...item, [field]: value } : item),
    }));
  }

  async function submit(event) {
    event.preventDefault();
    setError('');
    setSaving(true);
    try {
      await apiClient.post('/api/orders', {
        customerName: form.customerName.trim(),
        customerEmail: form.customerEmail.trim(),
        customerPhone: form.customerPhone.trim(),
        supplierId: form.supplierId ? Number(form.supplierId) : null,
        notes: form.notes.trim() || null,
        items: form.items.map((item) => ({ productId: Number(item.productId), quantity: Number(item.quantity) })),
      });
      onCreated();
    } catch (requestError) {
      setError(requestError.response?.data?.detail || 'The order could not be created.');
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="modal-backdrop">
      <section className="dayfive-modal" role="dialog" aria-modal="true" aria-labelledby="create-order-title">
        <div className="product-modal-header"><div><p className="product-eyebrow">NEW ORDER</p><h2 id="create-order-title">Create order</h2></div><button className="modal-close-button" type="button" onClick={onClose} disabled={saving} aria-label="Close">×</button></div>
        <form className="product-form" onSubmit={submit}>
          {error && <div className="product-feedback product-feedback--error" role="alert">{error}</div>}
          <div className="dayfive-form-grid">
            <label className="product-field"><span>Customer name *</span><input required maxLength={120} value={form.customerName} onChange={(event) => setForm({ ...form, customerName: event.target.value })} /></label>
            <label className="product-field"><span>Customer email *</span><input required type="email" maxLength={254} value={form.customerEmail} onChange={(event) => setForm({ ...form, customerEmail: event.target.value })} /></label>
            <label className="product-field"><span>Customer phone *</span><input required type="tel" pattern="[+]?[0-9][0-9 .()-]{5,22}[0-9]" value={form.customerPhone} onChange={(event) => setForm({ ...form, customerPhone: event.target.value })} /></label>
            <label className="product-field"><span>Supplier <small>Optional</small></span><select value={form.supplierId} onChange={(event) => setForm({ ...form, supplierId: event.target.value })}><option value="">No supplier association</option>{suppliers.filter((supplier) => supplier.status === 'ACTIVE').map((supplier) => <option value={supplier.id} key={supplier.id}>{supplier.supplierName}</option>)}</select></label>
          </div>
          <div className="dayfive-order-lines">
            <div className="dayfive-lines-heading"><strong>Order items *</strong><button className="dayfive-text-button" type="button" onClick={() => setForm({ ...form, items: [...form.items, { productId: '', quantity: '1' }] })}>+ Add item</button></div>
            {form.items.map((item, index) => {
              const product = products.find((candidate) => String(candidate.id) === item.productId);
              return <div className="dayfive-order-line" key={index}>
                <label className="product-field"><span>Product</span><select required value={item.productId} onChange={(event) => updateItem(index, 'productId', event.target.value)}><option value="">Choose product</option>{products.map((candidate) => <option value={candidate.id} key={candidate.id} disabled={candidate.currentStock <= 0}>{candidate.productName} · {candidate.currentStock} available</option>)}</select><small>{product ? `${product.currentStock} available · ${formatCurrency(product.unitPrice)} each` : 'Select from current product catalog'}</small></label>
                <label className="product-field"><span>Quantity</span><input required type="number" min="1" max={product?.currentStock ?? undefined} step="1" value={item.quantity} onChange={(event) => updateItem(index, 'quantity', event.target.value)} /></label>
                <div className="dayfive-line-total">{formatCurrency(product ? Number(product.unitPrice) * (Number(item.quantity) || 0) : 0)}</div>
                {form.items.length > 1 && <button className="dayfive-text-button dayfive-text-button--danger" type="button" onClick={() => setForm({ ...form, items: form.items.filter((_, itemIndex) => itemIndex !== index) })}>Remove</button>}
              </div>;
            })}
          </div>
          <label className="product-field"><span>Notes <small>Optional</small></span><textarea rows={2} maxLength={1000} value={form.notes} onChange={(event) => setForm({ ...form, notes: event.target.value })} /></label>
          <div className="dayfive-total-preview"><span>Estimated total <small>Final price calculated by server</small></span><strong>{formatCurrency(total)}</strong></div>
          <div className="product-modal-actions"><button className="product-secondary-button" type="button" onClick={onClose} disabled={saving}>Cancel</button><button className="product-primary-button" type="submit" disabled={saving || products.length === 0}>{saving ? 'Creating…' : 'Submit order'}</button></div>
        </form>
      </section>
    </div>
  );
}

function OrderDetails({ order, onClose, onStatusChange, canManage, preferences }) {
  const transitions = {
    PENDING: ['CONFIRMED', 'CANCELLED'],
    CONFIRMED: ['SHIPPED', 'CANCELLED'],
    SHIPPED: ['DELIVERED'],
    DELIVERED: [],
    CANCELLED: [],
  };
  const [updating, setUpdating] = useState(false);
  const [error, setError] = useState('');

  async function changeStatus(status) {
    if (status === 'CANCELLED' && !window.confirm(`Cancel ${order.orderNumber} and restore its stock?`)) return;
    setUpdating(true);
    setError('');
    try {
      await onStatusChange(order.id, status);
      onClose();
    } catch (requestError) {
      setError(requestError.response?.data?.detail || 'Order status could not be updated.');
    } finally {
      setUpdating(false);
    }
  }

  return (
    <div className="modal-backdrop">
      <section className="dayfive-modal dayfive-details" role="dialog" aria-modal="true" aria-labelledby="order-details-title">
        <div className="product-modal-header"><div><p className="product-eyebrow">ORDER DETAILS</p><h2 id="order-details-title">{order.orderNumber}</h2></div><button className="modal-close-button" type="button" onClick={onClose} aria-label="Close">×</button></div>
        {error && <div className="product-feedback product-feedback--error" role="alert">{error}</div>}
        <div className="dayfive-detail-grid"><div><span>Customer</span><strong>{order.customerName}</strong></div><div><span>Email</span><strong>{order.customerEmail}</strong></div><div><span>Phone</span><strong>{order.customerPhone}</strong></div><div><span>Order date</span><strong>{formatDateDisplay(order.orderDate, preferences.dateDisplayFormat)}</strong></div><div><span>Status</span><strong><span className={`dayfive-status dayfive-status--${order.status.toLowerCase()}`}>{order.status}</span></strong></div>{order.supplierName && <div><span>Supplier</span><strong>{order.supplierName}</strong></div>}</div>
        <div className="products-table-wrap"><table className="products-table"><thead><tr><th>Product</th><th>Qty</th><th>Unit price</th><th>Subtotal</th></tr></thead><tbody>{order.items.map((item) => <tr key={item.id}><td>{item.productName}</td><td>{item.quantity}</td><td>{formatCurrency(item.unitPrice)}</td><td>{formatCurrency(item.subtotal)}</td></tr>)}</tbody><tfoot><tr><th colSpan="3">Total</th><th>{formatCurrency(order.totalAmount)}</th></tr></tfoot></table></div>
        {order.notes && <p className="dayfive-notes"><strong>Notes:</strong> {order.notes}</p>}
        {canManage && transitions[order.status].length > 0 && <div className="dayfive-status-actions">{transitions[order.status].map((status) => <button key={status} className={status === 'CANCELLED' ? 'product-secondary-button dayfive-cancel-button' : 'product-primary-button'} type="button" disabled={updating} onClick={() => changeStatus(status)}>{updating ? 'Updating…' : status === 'CANCELLED' ? 'Cancel order' : `Mark ${status.toLowerCase()}`}</button>)}</div>}
      </section>
    </div>
  );
}

function OrdersPage() {
  const { user, preferences } = useAuth();
  const canManage = user.role === 'ADMIN' || user.role === 'MANAGER';
  const [orders, setOrders] = useState([]);
  const [products, setProducts] = useState([]);
  const [suppliers, setSuppliers] = useState([]);
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [feedback, setFeedback] = useState(null);
  const [refreshVersion, setRefreshVersion] = useState(0);
  const [creating, setCreating] = useState(false);
  const [selectedOrder, setSelectedOrder] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError('');
    Promise.all([
      apiClient.get('/api/orders', { signal: controller.signal }),
      apiClient.get('/api/products', { signal: controller.signal }),
      apiClient.get('/api/suppliers', { signal: controller.signal }),
    ]).then(([ordersResponse, productsResponse, suppliersResponse]) => {
      setOrders(ordersResponse.data);
      setProducts(productsResponse.data);
      setSuppliers(suppliersResponse.data);
    }).catch((error) => {
      if (!controller.signal.aborted) {
        setLoadError(error.response?.data?.detail || 'Orders could not be loaded.');
      }
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false);
    });
    return () => controller.abort();
  }, [refreshVersion]);

  const visibleOrders = useMemo(() => orders.filter((order) => {
    const term = search.trim().toLocaleLowerCase();
    return (!term || order.orderNumber.toLocaleLowerCase().includes(term) || order.customerName.toLocaleLowerCase().includes(term))
      && (!statusFilter || order.status === statusFilter);
  }), [orders, search, statusFilter]);

  async function updateStatus(orderId, status) {
    await apiClient.put(`/api/orders/${orderId}/status`, { status });
    setFeedback({ type: 'success', message: status === 'CANCELLED' ? 'Order cancelled and stock restored.' : `Order marked ${status.toLowerCase()}.` });
    setRefreshVersion((value) => value + 1);
  }

  async function orderCreated() {
    setCreating(false);
    setFeedback({ type: 'success', message: 'Order created and inventory updated.' });
    setRefreshVersion((value) => value + 1);
  }

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content">
        <header className="topbar"><div className="breadcrumb"><span>Workspace</span><span className="breadcrumb-divider">/</span><strong>Orders</strong></div><UserMenu /></header>
        <div className="dayfive-content">
          <section className="dayfive-heading"><div><p className="product-eyebrow">SALES</p><h1>Orders</h1><p className="products-description">Create, track, and manage customer orders.</p></div>{canManage && <button className="product-primary-button" type="button" onClick={() => { setCreating(true); setFeedback(null); }}>＋ Create order</button>}</section>
          {feedback && <div className={`product-feedback product-feedback--${feedback.type}`} role={feedback.type === 'error' ? 'alert' : 'status'}>{feedback.message}<button type="button" onClick={() => setFeedback(null)} aria-label="Dismiss message">×</button></div>}
          <section className="product-list-panel">
            <div className="product-list-toolbar"><div><h2>All orders</h2><p>{visibleOrders.length} {visibleOrders.length === 1 ? 'order' : 'orders'}</p></div><div className="dayfive-filters"><label className="product-search"><input type="search" value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Order number or customer" aria-label="Search orders" /></label><label className="dayfive-select"><span className="visually-hidden">Filter by status</span><select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}><option value="">All statuses</option>{statuses.map((status) => <option key={status} value={status}>{status}</option>)}</select></label></div></div>
            {loading ? <div className="dayfive-state" role="status"><span className="loading-spinner" /> Loading orders…</div>
              : loadError ? <div className="dayfive-state dayfive-state--error" role="alert">{loadError}</div>
                : visibleOrders.length === 0 ? <div className="dayfive-state">No orders found.</div>
                  : <div className="products-table-wrap"><table className="products-table"><thead><tr><th>Order number</th><th>Customer</th><th>Order date</th><th>Total</th><th>Status</th><th>Details</th></tr></thead><tbody>{visibleOrders.map((order) => <tr key={order.id}><td><strong>{order.orderNumber}</strong></td><td>{order.customerName}</td><td>{formatDateDisplay(order.orderDate, preferences.dateDisplayFormat)}</td><td>{formatCurrency(order.totalAmount)}</td><td><span className={`dayfive-status dayfive-status--${order.status.toLowerCase()}`}>{order.status}</span></td><td><button className="dayfive-text-button" type="button" onClick={() => setSelectedOrder(order)}>View details</button></td></tr>)}</tbody></table></div>}
          </section>
        </div>
      </main>
      {creating && <OrderForm products={products} suppliers={suppliers} onClose={() => setCreating(false)} onCreated={orderCreated} />}
      {selectedOrder && <OrderDetails order={selectedOrder} canManage={canManage} preferences={preferences} onClose={() => setSelectedOrder(null)} onStatusChange={updateStatus} />}
    </div>
  );
}

export default OrdersPage;
