import { useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext.jsx';
import apiClient from '../api/client.js';
import ProductFormModal from '../components/ProductFormModal.jsx';
import Sidebar from '../components/Sidebar.jsx';
import UserMenu from '../components/UserMenu.jsx';
import '../styles/products.css';

function getErrorMessage(error) {
  return error.response?.data?.detail || 'Products could not be loaded. Please try again.';
}

function formatPrice(price) {
  return Number(price).toLocaleString(undefined, {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}

function ProductsPage() {
  const { user } = useAuth();
  const canManageProducts = user.role === 'ADMIN' || user.role === 'MANAGER';
  const [products, setProducts] = useState([]);
  const [keyword, setKeyword] = useState('');
  const [category, setCategory] = useState('');
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [feedback, setFeedback] = useState(null);
  const [refreshVersion, setRefreshVersion] = useState(0);
  const [editingProduct, setEditingProduct] = useState(null);
  const [isCreating, setIsCreating] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    const debounce = window.setTimeout(async () => {
      setIsLoading(true);
      setLoadError('');

      try {
        let response;
        const searchTerm = keyword.trim();
        const categoryFilter = category.trim();

        if (categoryFilter) {
          response = await apiClient.get(
            `/api/products/category/${encodeURIComponent(categoryFilter)}`,
            { signal: controller.signal },
          );
          let results = response.data;
          if (searchTerm) {
            const normalizedKeyword = searchTerm.toLocaleLowerCase();
            results = results.filter(
              (product) =>
                product.productName.toLocaleLowerCase().includes(normalizedKeyword) ||
                product.sku.toLocaleLowerCase().includes(normalizedKeyword),
            );
          }
          setProducts(results);
        } else if (searchTerm) {
          response = await apiClient.get('/api/products/search', {
            params: { keyword: searchTerm },
            signal: controller.signal,
          });
          setProducts(response.data);
        } else {
          response = await apiClient.get('/api/products', {
            signal: controller.signal,
          });
          setProducts(response.data);
        }
      } catch (error) {
        if (!controller.signal.aborted) {
          setProducts([]);
          setLoadError(getErrorMessage(error));
        }
      } finally {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      }
    }, 250);

    return () => {
      window.clearTimeout(debounce);
      controller.abort();
    };
  }, [keyword, category, refreshVersion]);

  async function saveProduct(productData) {
    if (editingProduct) {
      await apiClient.put(`/api/products/${editingProduct.id}`, productData);
      setFeedback({ type: 'success', message: 'Product updated successfully.' });
    } else {
      await apiClient.post('/api/products', productData);
      setFeedback({ type: 'success', message: 'Product created successfully.' });
    }

    setEditingProduct(null);
    setIsCreating(false);
    setRefreshVersion((version) => version + 1);
  }

  async function deleteProduct(product) {
    const confirmed = window.confirm(
      `Delete "${product.productName}"? This action cannot be undone.`,
    );
    if (!confirmed) {
      return;
    }

    setFeedback(null);
    try {
      await apiClient.delete(`/api/products/${product.id}`);
      setFeedback({ type: 'success', message: 'Product deleted successfully.' });
      setRefreshVersion((version) => version + 1);
    } catch (error) {
      setFeedback({
        type: 'error',
        message:
          error.response?.data?.detail || 'Product could not be deleted. Please try again.',
      });
    }
  }

  function clearFilters() {
    setKeyword('');
    setCategory('');
  }

  const hasFilters = keyword.trim() !== '' || category.trim() !== '';

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content" id="products">
        <header className="topbar">
          <div className="breadcrumb">
            <span>Workspace</span>
            <span className="breadcrumb-divider">/</span>
            <strong>Products</strong>
          </div>
          <UserMenu />
        </header>

        <div className="products-content">
          <section className="products-heading">
            <div>
              <p className="product-eyebrow">CATALOG</p>
              <h1>Products</h1>
              <p className="products-description">
                Keep your product details organized in one place.
              </p>
            </div>
            {canManageProducts && (
              <button
                className="product-primary-button"
                type="button"
                onClick={() => {
                  setFeedback(null);
                  setIsCreating(true);
                }}
              >
                <span aria-hidden="true">+</span>
                Add product
              </button>
            )}
          </section>

          {feedback && (
            <div
              className={`product-feedback product-feedback--${feedback.type}`}
              role={feedback.type === 'error' ? 'alert' : 'status'}
              aria-live="polite"
            >
              {feedback.message}
              <button
                type="button"
                aria-label="Dismiss message"
                onClick={() => setFeedback(null)}
              >
                ×
              </button>
            </div>
          )}

          <section className="product-list-panel" aria-label="Product catalog">
            <div className="product-list-toolbar">
              <div>
                <h2>All products</h2>
                <p>
                  {products.length} {products.length === 1 ? 'product' : 'products'}
                  {hasFilters ? ' found' : ''}
                </p>
              </div>
              <div className="product-filters">
                <label className="product-search">
                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="1.8"
                    strokeLinecap="round"
                    aria-hidden="true"
                  >
                    <circle cx="10.8" cy="10.8" r="6.8" />
                    <path d="m16 16 4.5 4.5" />
                  </svg>
                  <input
                    type="search"
                    value={keyword}
                    onChange={(event) => setKeyword(event.target.value)}
                    placeholder="Search name or SKU"
                    aria-label="Search products by name or SKU"
                  />
                </label>
                <label className="category-filter">
                  <span className="visually-hidden">Filter by category</span>
                  <input
                    type="search"
                    value={category}
                    onChange={(event) => setCategory(event.target.value)}
                    placeholder="Filter category"
                    aria-label="Filter products by category"
                  />
                </label>
                {hasFilters && (
                  <button
                    className="clear-filters-button"
                    type="button"
                    onClick={clearFilters}
                  >
                    Clear
                  </button>
                )}
              </div>
            </div>

            {loadError ? (
              <div className="products-state products-state--error" role="alert">
                <strong>Couldn&apos;t load products</strong>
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
              <div className="products-state" role="status">
                <span className="loading-spinner" />
                Loading products…
              </div>
            ) : products.length === 0 ? (
              <div className="products-state">
                <span className="products-empty-icon" aria-hidden="true">▦</span>
                <strong>{hasFilters ? 'No matching products' : 'No products yet'}</strong>
                <p>
                  {hasFilters
                    ? 'Try another search or clear the filters.'
                    : canManageProducts
                      ? 'Add your first product to start building the catalog.'
                      : 'Products added by your team will appear here.'}
                </p>
                {hasFilters && (
                  <button
                    className="clear-filters-button"
                    type="button"
                    onClick={clearFilters}
                  >
                    Clear filters
                  </button>
                )}
              </div>
            ) : (
              <div className="products-table-wrap">
                <table className="products-table">
                  <thead>
                    <tr>
                      <th scope="col">Product</th>
                      <th scope="col">SKU</th>
                      <th scope="col">Category</th>
                      <th scope="col">Unit price</th>
                      <th scope="col">Current stock</th>
                      <th scope="col">Minimum level</th>
                      {canManageProducts && <th scope="col">Actions</th>}
                    </tr>
                  </thead>
                  <tbody>
                    {products.map((product) => (
                      <tr key={product.id}>
                        <td>
                          <span className="table-product-name">{product.productName}</span>
                          {product.description && (
                            <span className="table-product-description">
                              {product.description}
                            </span>
                          )}
                        </td>
                        <td>
                          <span className="sku-badge">{product.sku}</span>
                        </td>
                        <td>{product.category}</td>
                        <td className="price-cell">{formatPrice(product.unitPrice)}</td>
                        <td>{product.currentStock}</td>
                        <td>{product.minimumStockLevel}</td>
                        {canManageProducts && (
                          <td>
                            <div className="product-row-actions">
                              <button
                                type="button"
                                onClick={() => {
                                  setFeedback(null);
                                  setEditingProduct(product);
                                }}
                                aria-label={`Edit ${product.productName}`}
                              >
                                Edit
                              </button>
                              <button
                                className="delete-action"
                                type="button"
                                onClick={() => deleteProduct(product)}
                                aria-label={`Delete ${product.productName}`}
                              >
                                Delete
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
        </div>
      </main>

      {(isCreating || editingProduct) && (
        <ProductFormModal
          product={editingProduct}
          onClose={() => {
            setIsCreating(false);
            setEditingProduct(null);
          }}
          onSave={saveProduct}
        />
      )}
    </div>
  );
}

export default ProductsPage;
