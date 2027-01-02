import { useEffect, useState } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Line,
  LineChart,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import apiClient from '../api/client.js';
import Sidebar from '../components/Sidebar.jsx';
import UserMenu from '../components/UserMenu.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import { downloadCsv } from '../utils/csv.js';
import { formatDateDisplay } from '../utils/dateFormat.js';
import '../styles/dashboard.css';
import '../styles/products.css';
import '../styles/day-five.css';
import '../styles/inventory.css';
import '../styles/reports-settings.css';

const ORDER_COLORS = ['#d8b4fe', '#a78bfa', '#c084fc', '#e879f9', '#8b5cf6'];

function formatCurrency(value) {
  return Number(value || 0).toLocaleString('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  });
}

function ReportMetric({ label, value, accent = 'green' }) {
  return (
    <article className={`report-metric report-metric--${accent}`}>
      <span>{label}</span>
      <strong>{value}</strong>
    </article>
  );
}

function ExportButton({ filename, headers, rows, disabled = false }) {
  return (
    <button
      className="product-secondary-button"
      type="button"
      disabled={disabled}
      onClick={() => downloadCsv(filename, headers, rows)}
    >
      Export CSV
    </button>
  );
}

function ReportSection({ title, description, exportButton, children }) {
  return (
    <section className="report-section">
      <div className="report-section-heading">
        <div>
          <h2>{title}</h2>
          <p>{description}</p>
        </div>
        {exportButton}
      </div>
      {children}
    </section>
  );
}

function EmptyReport({ children = 'No records match the selected filters.' }) {
  return <div className="report-empty">{children}</div>;
}

function ReportsPage() {
  const { preferences } = useAuth();
  const [products, setProducts] = useState([]);
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [productId, setProductId] = useState('');
  const [movementType, setMovementType] = useState('');
  const [filters, setFilters] = useState({ startDate: '', endDate: '', productId: '', movementType: '' });
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [filterError, setFilterError] = useState('');
  const [refreshVersion, setRefreshVersion] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    const params = {
      startDate: filters.startDate || undefined,
      endDate: filters.endDate || undefined,
    };
    const movementParams = {
      ...params,
      productId: filters.productId || undefined,
      movementType: filters.movementType || undefined,
    };

    setLoading(true);
    setError('');
    Promise.all([
      apiClient.get('/api/reports/inventory-valuation', { signal: controller.signal }),
      apiClient.get('/api/reports/sales-orders', { params, signal: controller.signal }),
      apiClient.get('/api/reports/stock-movements', { params: movementParams, signal: controller.signal }),
      apiClient.get('/api/reports/low-stock', { signal: controller.signal }),
      apiClient.get('/api/reports/suppliers', { params, signal: controller.signal }),
      apiClient.get('/api/products', { signal: controller.signal }),
    ])
      .then(([valuation, sales, movements, lowStock, suppliers, productResponse]) => {
        setData({
          valuation: valuation.data,
          sales: sales.data,
          movements: movements.data,
          lowStock: lowStock.data,
          suppliers: suppliers.data,
        });
        setProducts(productResponse.data);
      })
      .catch((requestError) => {
        if (!controller.signal.aborted) {
          setData(null);
          setError(requestError.response?.data?.detail || 'Reports could not be loaded. Please try again.');
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      });

    return () => controller.abort();
  }, [filters, refreshVersion]);

  function applyFilters(event) {
    event.preventDefault();
    if (startDate && endDate && startDate > endDate) {
      setFilterError('Start date must be on or before end date.');
      return;
    }
    setFilterError('');
    setFilters({ startDate, endDate, productId, movementType });
  }

  function resetFilters() {
    setStartDate('');
    setEndDate('');
    setProductId('');
    setMovementType('');
    setFilterError('');
    setFilters({ startDate: '', endDate: '', productId: '', movementType: '' });
  }

  const exportValuation = data?.valuation.products.map((row) => [
    row.productName,
    row.sku,
    row.currentStock,
    row.unitPrice,
    row.stockValue,
  ]) || [];
  const exportOrders = data?.sales.orders.map((row) => [
    row.orderNumber,
    row.customerName,
    formatDateDisplay(row.orderDate, preferences.dateDisplayFormat),
    row.totalAmount,
    row.status,
  ]) || [];
  const exportMovements = data?.movements.movements.map((row) => [
    row.productName,
    row.sku,
    row.movementType,
    row.quantity,
    row.reason,
    formatDateDisplay(row.createdAt, preferences.dateDisplayFormat, true),
    row.reference,
  ]) || [];
  const exportLowStock = data?.lowStock.products.map((row) => [
    row.productName,
    row.sku,
    row.currentStock,
    row.minimumStockLevel,
    row.deficitQuantity,
    row.stockStatus,
  ]) || [];
  const exportSuppliers = data?.suppliers.suppliers.map((row) => [
    row.supplierName,
    row.contactPerson,
    row.email,
    row.phone,
    row.orderCount,
    row.deliveredOrderValue,
  ]) || [];

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content">
        <header className="topbar">
          <div className="breadcrumb"><span>Workspace</span><span className="breadcrumb-divider">/</span><strong>Reports</strong></div>
          <UserMenu />
        </header>
        <div className="reports-content">
          <section className="reports-heading">
            <div>
              <p className="product-eyebrow">BUSINESS INSIGHTS</p>
              <h1>Reports</h1>
              <p className="products-description">Explore current inventory value and activity from your saved records.</p>
            </div>
          </section>

          <form className="report-filter-bar" onSubmit={applyFilters}>
            <label className="product-field"><span>Start date</span><input type="date" value={startDate} onChange={(event) => setStartDate(event.target.value)} /></label>
            <label className="product-field"><span>End date</span><input type="date" value={endDate} onChange={(event) => setEndDate(event.target.value)} /></label>
            <label className="product-field"><span>Movement product</span><select value={productId} onChange={(event) => setProductId(event.target.value)}><option value="">All products</option>{products.map((product) => <option value={product.id} key={product.id}>{product.productName} · {product.sku}</option>)}</select></label>
            <label className="product-field"><span>Movement type</span><select value={movementType} onChange={(event) => setMovementType(event.target.value)}><option value="">All movement types</option><option value="IN">Stock in</option><option value="OUT">Stock out</option></select></label>
            <div className="report-filter-actions"><button className="product-primary-button" type="submit">Apply filters</button><button className="product-secondary-button" type="button" onClick={resetFilters}>Reset</button></div>
          </form>
          {filterError && <p className="report-error" role="alert">{filterError}</p>}

          {loading ? (
            <div className="report-state" role="status"><span className="loading-spinner" /> Loading reports…</div>
          ) : error ? (
            <div className="report-state report-state--error" role="alert">
              <strong>Reports are unavailable</strong><span>{error}</span>
              <button className="product-secondary-button" type="button" onClick={() => setRefreshVersion((value) => value + 1)}>Try again</button>
            </div>
          ) : data ? (
            <div className="reports-grid">
              <ReportSection
                title="Inventory valuation"
                description="Current stock multiplied by each product's saved unit price. Date filters do not change this current-state snapshot."
                exportButton={<ExportButton filename="stockwise-inventory-valuation.csv" headers={['Product', 'SKU', 'Current stock', 'Unit price (INR)', 'Stock value (INR)']} rows={exportValuation} disabled={exportValuation.length === 0} />}
              >
                <div className="report-metrics">
                  <ReportMetric label="Total products" value={data.valuation.totalProducts} />
                  <ReportMetric label="Inventory units" value={data.valuation.totalInventoryUnits} accent="blue" />
                  <ReportMetric label="Total valuation" value={formatCurrency(data.valuation.totalInventoryValue)} accent="purple" />
                </div>
                {data.valuation.products.length ? (
                  <>
                    <div className="report-chart report-chart--wide">
                      <ResponsiveContainer width="100%" height="100%">
                        <BarChart data={data.valuation.products} margin={{ top: 10, right: 18, left: 8, bottom: 45 }}>
                          <CartesianGrid strokeDasharray="3 3" vertical={false} />
                          <XAxis dataKey="productName" angle={-25} textAnchor="end" interval={0} height={65} />
                          <YAxis tickFormatter={(value) => `₹${value}`} />
                          <Tooltip formatter={(value, _name, item) => [formatCurrency(value), `${item.payload.currentStock} units · ${formatCurrency(item.payload.unitPrice)} each`]} />
                          <Bar dataKey="stockValue" name="Stock value" fill="#c084fc" radius={[4, 4, 0, 0]} />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                    <div className="report-table-wrap"><table className="products-table"><thead><tr><th>Product</th><th>SKU</th><th>Current stock</th><th>Unit price</th><th>Total stock value</th></tr></thead><tbody>{data.valuation.products.map((row) => <tr key={row.productId}><td>{row.productName}</td><td>{row.sku}</td><td>{row.currentStock}</td><td>{formatCurrency(row.unitPrice)}</td><td>{formatCurrency(row.stockValue)}</td></tr>)}</tbody></table></div>
                  </>
                ) : <EmptyReport>No products are available for valuation.</EmptyReport>}
              </ReportSection>

              <ReportSection
                title="Sales and orders"
                description="Order totals include every status. Sales revenue excludes cancelled orders."
                exportButton={<ExportButton filename="stockwise-sales-orders.csv" headers={['Order number', 'Customer', 'Order date', 'Total amount (INR)', 'Status']} rows={exportOrders} disabled={exportOrders.length === 0} />}
              >
                <div className="report-metrics report-metrics--compact">
                  <ReportMetric label="Total orders" value={data.sales.totalOrders} />
                  <ReportMetric label="Revenue" value={formatCurrency(data.sales.totalSalesRevenue)} accent="blue" />
                  <ReportMetric label="Pending" value={data.sales.pendingOrders} accent="amber" />
                  <ReportMetric label="Confirmed" value={data.sales.confirmedOrders} accent="purple" />
                  <ReportMetric label="Delivered" value={data.sales.deliveredOrders} accent="green" />
                  <ReportMetric label="Cancelled" value={data.sales.cancelledOrders} accent="rose" />
                </div>
                <div className="report-chart-row">
                  <div className="report-chart">
                    <h3>Revenue trend <small>by {data.sales.trendInterval.toLowerCase()}</small></h3>
                    {data.sales.revenueTrend.length ? <ResponsiveContainer width="100%" height="100%">
                      <LineChart data={data.sales.revenueTrend} margin={{ top: 10, right: 15, left: 8, bottom: 8 }}>
                        <CartesianGrid strokeDasharray="3 3" vertical={false} />
                        <XAxis dataKey="periodStart" tickFormatter={(value) => formatDateDisplay(value, preferences.dateDisplayFormat)} />
                        <YAxis tickFormatter={(value) => `₹${value}`} />
                        <Tooltip labelFormatter={(value) => formatDateDisplay(value, preferences.dateDisplayFormat)} formatter={(value) => formatCurrency(value)} />
                        <Line type="monotone" dataKey="revenue" name="Revenue" stroke="#e879f9" strokeWidth={3} dot={{ r: 3 }} />
                      </LineChart>
                    </ResponsiveContainer> : <EmptyReport>No non-cancelled revenue in this date range.</EmptyReport>}
                  </div>
                  <div className="report-chart">
                    <h3>Order status</h3>
                    {data.sales.statusCounts.some((row) => row.count > 0) ? <ResponsiveContainer width="100%" height="100%">
                      <PieChart>
                        <Pie data={data.sales.statusCounts.filter((row) => row.count > 0)} dataKey="count" nameKey="status" innerRadius="52%" outerRadius="76%" paddingAngle={3}>
                          {data.sales.statusCounts.filter((row) => row.count > 0).map((row) => <Cell key={row.status} fill={ORDER_COLORS[data.sales.statusCounts.findIndex((entry) => entry.status === row.status)]} />)}
                        </Pie>
                        <Tooltip />
                        <Legend />
                      </PieChart>
                    </ResponsiveContainer> : <EmptyReport>No orders in this date range.</EmptyReport>}
                  </div>
                </div>
                {data.sales.orders.length ? <div className="report-table-wrap"><table className="products-table"><thead><tr><th>Order number</th><th>Customer</th><th>Order date</th><th>Total</th><th>Status</th></tr></thead><tbody>{data.sales.orders.map((row) => <tr key={row.orderId}><td>{row.orderNumber}</td><td>{row.customerName}</td><td>{formatDateDisplay(row.orderDate, preferences.dateDisplayFormat)}</td><td>{formatCurrency(row.totalAmount)}</td><td><span className={`dayfive-status dayfive-status--${row.status.toLowerCase()}`}>{row.status}</span></td></tr>)}</tbody></table></div> : <EmptyReport />}
              </ReportSection>

              <ReportSection
                title="Stock movements"
                description="Movement totals and rows reflect the selected date, product, and movement-type filters."
                exportButton={<ExportButton filename="stockwise-stock-movements.csv" headers={['Product', 'SKU', 'Type', 'Quantity', 'Reason', 'Date and time', 'Reference']} rows={exportMovements} disabled={exportMovements.length === 0} />}
              >
                <div className="report-metrics">
                  <ReportMetric label="Total stock in" value={data.movements.totalStockIn} />
                  <ReportMetric label="Total stock out" value={data.movements.totalStockOut} accent="rose" />
                  <ReportMetric label="Net movement" value={data.movements.netMovement} accent="blue" />
                </div>
                <div className="report-chart report-chart--wide">
                  <h3>Stock in vs. stock out <small>by {data.movements.trendInterval.toLowerCase()}</small></h3>
                  {data.movements.movementTrend.length ? <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={data.movements.movementTrend} margin={{ top: 10, right: 18, left: 8, bottom: 8 }}>
                      <CartesianGrid strokeDasharray="3 3" vertical={false} />
                      <XAxis dataKey="periodStart" tickFormatter={(value) => formatDateDisplay(value, preferences.dateDisplayFormat)} />
                      <YAxis />
                      <Tooltip labelFormatter={(value) => formatDateDisplay(value, preferences.dateDisplayFormat)} />
                      <Legend />
                      <Bar dataKey="stockIn" name="Stock in" fill="#e879f9" radius={[3, 3, 0, 0]} />
                      <Bar dataKey="stockOut" name="Stock out" fill="#a78bfa" radius={[3, 3, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer> : <EmptyReport />}
                </div>
                {data.movements.movements.length ? <div className="report-table-wrap"><table className="products-table"><thead><tr><th>Product</th><th>SKU</th><th>Type</th><th>Quantity</th><th>Reason</th><th>Date and time</th><th>Reference</th></tr></thead><tbody>{data.movements.movements.map((row) => <tr key={row.movementId}><td>{row.productName}</td><td>{row.sku}</td><td>{row.movementType}</td><td>{row.quantity}</td><td>{row.reason}</td><td>{formatDateDisplay(row.createdAt, preferences.dateDisplayFormat, true)}</td><td>{row.reference || '—'}</td></tr>)}</tbody></table></div> : <EmptyReport />}
              </ReportSection>

              <ReportSection
                title="Low stock"
                description="Products at or below their own minimum stock level. Deficit is the number of units below that minimum."
                exportButton={<ExportButton filename="stockwise-low-stock.csv" headers={['Product', 'SKU', 'Current stock', 'Minimum stock level', 'Deficit quantity', 'Stock status']} rows={exportLowStock} disabled={exportLowStock.length === 0} />}
              >
                <div className="report-metrics"><ReportMetric label="Low-stock products" value={data.lowStock.lowStockProducts} accent="amber" /><ReportMetric label="Total deficit units" value={data.lowStock.totalDeficitQuantity} accent="rose" /></div>
                {data.lowStock.products.length ? (
                  <>
                    <div className="report-chart report-chart--wide">
                      <ResponsiveContainer width="100%" height="100%">
                        <BarChart data={data.lowStock.products} margin={{ top: 10, right: 18, left: 8, bottom: 45 }}>
                          <CartesianGrid strokeDasharray="3 3" vertical={false} />
                          <XAxis dataKey="productName" angle={-25} textAnchor="end" interval={0} height={65} />
                          <YAxis />
                          <Tooltip />
                          <Legend />
                          <Bar dataKey="currentStock" name="Current stock" fill="#e879f9" />
                          <Bar dataKey="minimumStockLevel" name="Minimum level" fill="#8b5cf6" />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                    <div className="report-table-wrap"><table className="products-table"><thead><tr><th>Product</th><th>SKU</th><th>Current stock</th><th>Minimum level</th><th>Deficit</th><th>Status</th></tr></thead><tbody>{data.lowStock.products.map((row) => <tr key={row.productId}><td>{row.productName}</td><td>{row.sku}</td><td>{row.currentStock}</td><td>{row.minimumStockLevel}</td><td>{row.deficitQuantity}</td><td><span className={`health-badge health-badge--${row.stockStatus.toLowerCase()}`}>{row.stockStatus}</span></td></tr>)}</tbody></table></div>
                  </>
                ) : <EmptyReport>No products are at or below their minimum stock levels.</EmptyReport>}
              </ReportSection>

              <ReportSection
                title="Suppliers"
                description="Order counts include associated orders in the selected date range. Delivered value sums delivered orders only."
                exportButton={<ExportButton filename="stockwise-suppliers.csv" headers={['Supplier', 'Contact person', 'Email', 'Phone', 'Order count', 'Delivered order value (INR)']} rows={exportSuppliers} disabled={exportSuppliers.length === 0} />}
              >
                {data.suppliers.suppliers.length ? <div className="report-table-wrap"><table className="products-table"><thead><tr><th>Supplier</th><th>Contact person</th><th>Email</th><th>Phone</th><th>Order count</th><th>Delivered order value</th></tr></thead><tbody>{data.suppliers.suppliers.map((row) => <tr key={row.supplierId}><td>{row.supplierName}</td><td>{row.contactPerson}</td><td>{row.email}</td><td>{row.phone}</td><td>{row.orderCount}</td><td>{formatCurrency(row.deliveredOrderValue)}</td></tr>)}</tbody></table></div> : <EmptyReport>No suppliers have been added.</EmptyReport>}
              </ReportSection>
            </div>
          ) : null}
        </div>
      </main>
    </div>
  );
}

export default ReportsPage;
