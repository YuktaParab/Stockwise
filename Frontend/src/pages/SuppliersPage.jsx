import { useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext.jsx';
import apiClient from '../api/client.js';
import Sidebar from '../components/Sidebar.jsx';
import UserMenu from '../components/UserMenu.jsx';
import '../styles/day-five.css';

const emptySupplier = {
  supplierName: '',
  contactPerson: '',
  email: '',
  phone: '',
  address: '',
  status: 'ACTIVE',
};

function SuppliersPage() {
  const { user } = useAuth();
  const canManage = user.role === 'ADMIN' || user.role === 'MANAGER';
  const [suppliers, setSuppliers] = useState([]);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [feedback, setFeedback] = useState(null);
  const [refreshVersion, setRefreshVersion] = useState(0);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(emptySupplier);
  const [formOpen, setFormOpen] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError('');
    apiClient.get('/api/suppliers', { signal: controller.signal })
      .then(({ data }) => setSuppliers(data))
      .catch((error) => {
        if (!controller.signal.aborted) {
          setSuppliers([]);
          setLoadError(error.response?.data?.detail || 'Suppliers could not be loaded.');
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [refreshVersion]);

  const visibleSuppliers = suppliers.filter((supplier) =>
    supplier.supplierName.toLocaleLowerCase().includes(search.trim().toLocaleLowerCase()),
  );

  function startCreate() {
    setEditing(null);
    setForm({ ...emptySupplier });
    setFormOpen(true);
    setFeedback(null);
  }

  function startEdit(supplier) {
    setEditing(supplier);
    setFormOpen(true);
    setForm({
      supplierName: supplier.supplierName,
      contactPerson: supplier.contactPerson,
      email: supplier.email,
      phone: supplier.phone,
      address: supplier.address,
      status: supplier.status,
    });
    setFeedback(null);
  }

  async function submitSupplier(event) {
    event.preventDefault();
    setSaving(true);
    setFeedback(null);
    const body = {
      ...form,
      supplierName: form.supplierName.trim(),
      contactPerson: form.contactPerson.trim(),
      email: form.email.trim(),
      phone: form.phone.trim(),
      address: form.address.trim(),
    };
    try {
      if (editing) {
        await apiClient.put(`/api/suppliers/${editing.id}`, body);
        setFeedback({ type: 'success', message: 'Supplier updated successfully.' });
      } else {
        await apiClient.post('/api/suppliers', body);
        setFeedback({ type: 'success', message: 'Supplier created successfully.' });
      }
      setEditing(null);
      setForm({ ...emptySupplier });
      setFormOpen(false);
      setRefreshVersion((value) => value + 1);
    } catch (error) {
      setFeedback({
        type: 'error',
        message: error.response?.data?.detail || 'Supplier could not be saved.',
      });
    } finally {
      setSaving(false);
    }
  }

  async function deleteSupplier(supplier) {
    if (!window.confirm(`Delete "${supplier.supplierName}"? This cannot be undone.`)) return;
    setFeedback(null);
    try {
      await apiClient.delete(`/api/suppliers/${supplier.id}`);
      setFeedback({ type: 'success', message: 'Supplier deleted successfully.' });
      setRefreshVersion((value) => value + 1);
    } catch (error) {
      setFeedback({
        type: 'error',
        message: error.response?.data?.detail || 'Supplier could not be deleted.',
      });
    }
  }

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content">
        <header className="topbar">
          <div className="breadcrumb"><span>Workspace</span><span className="breadcrumb-divider">/</span><strong>Suppliers</strong></div>
          <UserMenu />
        </header>
        <div className="dayfive-content">
          <section className="dayfive-heading">
            <div>
              <p className="product-eyebrow">PARTNERS</p>
              <h1>Suppliers</h1>
              <p className="products-description">Manage supplier contacts and availability.</p>
            </div>
            {canManage && <button className="product-primary-button" type="button" onClick={startCreate}>＋ Add supplier</button>}
          </section>

          {feedback && <div className={`product-feedback product-feedback--${feedback.type}`} role={feedback.type === 'error' ? 'alert' : 'status'}>{feedback.message}</div>}

          {formOpen && canManage && (
            <form className="dayfive-form" onSubmit={submitSupplier}>
              <h2>{editing ? 'Edit supplier' : 'Add supplier'}</h2>
              <div className="dayfive-form-grid">
                <label className="product-field"><span>Supplier name *</span><input required maxLength={120} value={form.supplierName} onChange={(event) => setForm({ ...form, supplierName: event.target.value })} /></label>
                <label className="product-field"><span>Contact person *</span><input required maxLength={120} value={form.contactPerson} onChange={(event) => setForm({ ...form, contactPerson: event.target.value })} /></label>
                <label className="product-field"><span>Email *</span><input required type="email" maxLength={254} value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} /></label>
                <label className="product-field"><span>Phone *</span><input required type="tel" pattern="[+]?[0-9][0-9 .()-]{5,22}[0-9]" value={form.phone} onChange={(event) => setForm({ ...form, phone: event.target.value })} /></label>
                <label className="product-field"><span>Status *</span><select value={form.status} onChange={(event) => setForm({ ...form, status: event.target.value })}><option value="ACTIVE">Active</option><option value="INACTIVE">Inactive</option></select></label>
                <label className="product-field dayfive-form-wide"><span>Address *</span><textarea required maxLength={1000} rows={2} value={form.address} onChange={(event) => setForm({ ...form, address: event.target.value })} /></label>
              </div>
              <div className="dayfive-actions">
                <button className="product-secondary-button" type="button" onClick={() => { setEditing(null); setForm({ ...emptySupplier }); setFormOpen(false); }}>Cancel</button>
                <button className="product-primary-button" type="submit" disabled={saving}>{saving ? 'Saving…' : editing ? 'Save changes' : 'Create supplier'}</button>
              </div>
            </form>
          )}

          <section className="product-list-panel">
            <div className="product-list-toolbar">
              <div><h2>All suppliers</h2><p>{visibleSuppliers.length} {visibleSuppliers.length === 1 ? 'supplier' : 'suppliers'}</p></div>
              <label className="product-search"><input type="search" value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search supplier name" aria-label="Search suppliers by name" /></label>
            </div>
            {loading ? <div className="dayfive-state" role="status"><span className="loading-spinner" /> Loading suppliers…</div>
              : loadError ? <div className="dayfive-state dayfive-state--error" role="alert">{loadError}</div>
                : visibleSuppliers.length === 0 ? <div className="dayfive-state">No suppliers found.</div>
                  : <div className="products-table-wrap"><table className="products-table">
                    <thead><tr><th>Supplier</th><th>Contact</th><th>Email</th><th>Phone</th><th>Status</th>{canManage && <th>Actions</th>}</tr></thead>
                    <tbody>{visibleSuppliers.map((supplier) => <tr key={supplier.id}>
                      <td><strong>{supplier.supplierName}</strong></td><td>{supplier.contactPerson}</td><td>{supplier.email}</td><td>{supplier.phone}</td>
                      <td><span className={`dayfive-status dayfive-status--${supplier.status.toLowerCase()}`}>{supplier.status}</span></td>
                      {canManage && <td className="dayfive-row-actions"><button type="button" className="dayfive-text-button" onClick={() => startEdit(supplier)}>Edit</button><button type="button" className="dayfive-text-button dayfive-text-button--danger" onClick={() => deleteSupplier(supplier)}>Delete</button></td>}
                    </tr>)}</tbody>
                  </table></div>}
          </section>
        </div>
      </main>
    </div>
  );
}

export default SuppliersPage;
