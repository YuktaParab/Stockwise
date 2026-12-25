import { useEffect, useState } from 'react';
import apiClient from '../api/client.js';

function ProductFormModal({ product, onClose, onSave }) {
  const [form, setForm] = useState({
    productName: product?.productName || '',
    sku: product?.sku || '',
    description: product?.description || '',
    category: product?.category || '',
    unitPrice: product ? String(product.unitPrice) : '',
    minimumStockLevel: product ? String(product.minimumStockLevel) : '',
    supplierName: product?.supplierName || '',
  });
  const [error, setError] = useState('');
  const [isSaving, setIsSaving] = useState(false);
  const [defaultThreshold, setDefaultThreshold] = useState(null);
  const [settingsWarning, setSettingsWarning] = useState('');

  useEffect(() => {
    if (product) {
      return undefined;
    }

    const controller = new AbortController();
    apiClient.get('/api/settings/inventory', { signal: controller.signal })
      .then(({ data }) => {
        setDefaultThreshold(data.defaultLowStockThreshold);
        setForm((currentForm) => currentForm.minimumStockLevel
          ? currentForm
          : { ...currentForm, minimumStockLevel: String(data.defaultLowStockThreshold) });
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setSettingsWarning('Leave the threshold blank to use the configured server default.');
        }
      });

    return () => controller.abort();
  }, [product]);

  function updateField(event) {
    const { name, value } = event.target;
    setForm((currentForm) => ({ ...currentForm, [name]: value }));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    setError('');
    setIsSaving(true);

    try {
      await onSave({
        productName: form.productName.trim(),
        sku: form.sku.trim(),
        description: form.description.trim() || null,
        category: form.category.trim(),
        unitPrice: Number(form.unitPrice),
        minimumStockLevel: form.minimumStockLevel === '' ? null : Number(form.minimumStockLevel),
        supplierName: form.supplierName.trim() || null,
      });
    } catch (requestError) {
      setError(
        requestError.response?.data?.detail ||
          'The product could not be saved. Please try again.',
      );
    } finally {
      setIsSaving(false);
    }
  }

  return (
    <div className="modal-backdrop">
      <section
        className="product-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="product-modal-title"
      >
        <div className="product-modal-header">
          <div>
            <p className="product-eyebrow">{product ? 'EDIT ITEM' : 'NEW ITEM'}</p>
            <h2 id="product-modal-title">
              {product ? 'Edit product' : 'Add a product'}
            </h2>
          </div>
          <button
            className="modal-close-button"
            type="button"
            onClick={onClose}
            aria-label="Close product form"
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
            <label className="product-field">
              <span>Product name <b aria-hidden="true">*</b></span>
              <input
                autoFocus
                name="productName"
                value={form.productName}
                onChange={updateField}
                maxLength={120}
                required
              />
            </label>

            <label className="product-field">
              <span>SKU <b aria-hidden="true">*</b></span>
              <input
                name="sku"
                value={form.sku}
                onChange={updateField}
                maxLength={64}
                required
              />
            </label>

            <label className="product-field">
              <span>Category <b aria-hidden="true">*</b></span>
              <input
                name="category"
                value={form.category}
                onChange={updateField}
                maxLength={80}
                required
              />
            </label>

            <label className="product-field">
              <span>Unit price (INR) <b aria-hidden="true">*</b></span>
              <input
                name="unitPrice"
                type="number"
                min="0"
                step="0.01"
                value={form.unitPrice}
                onChange={updateField}
                required
              />
            </label>

            <label className="product-field">
              <span>Minimum stock level</span>
              <input
                name="minimumStockLevel"
                type="number"
                min="0"
                step="1"
                value={form.minimumStockLevel}
                onChange={updateField}
                required={Boolean(product)}
              />
            </label>

            <p className="product-stock-note product-field--wide">
              {product
                ? `Current stock is ${product.currentStock}. Use Inventory to record stock changes.`
                : `New products start with zero stock. Use Inventory to record stock-in.${defaultThreshold !== null ? ` Default threshold: ${defaultThreshold}.` : ''} ${settingsWarning}`}
            </p>

            <label className="product-field product-field--wide">
              <span>Supplier name <small>Optional</small></span>
              <input
                name="supplierName"
                value={form.supplierName}
                onChange={updateField}
                maxLength={120}
              />
            </label>

            <label className="product-field product-field--wide">
              <span>Description <small>Optional</small></span>
              <textarea
                name="description"
                value={form.description}
                onChange={updateField}
                maxLength={1000}
                rows={3}
              />
            </label>
          </div>

          <div className="product-modal-actions">
            <button
              className="product-secondary-button"
              type="button"
              onClick={onClose}
              disabled={isSaving}
            >
              Cancel
            </button>
            <button className="product-primary-button" type="submit" disabled={isSaving}>
              {isSaving ? 'Saving…' : product ? 'Save changes' : 'Create product'}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}

export default ProductFormModal;
