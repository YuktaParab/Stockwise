import { useEffect, useState } from 'react';
import apiClient from '../api/client.js';
import Sidebar from '../components/Sidebar.jsx';
import UserMenu from '../components/UserMenu.jsx';
import '../styles/intelligence.css';

const riskLevels = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW'];

function StockIntelligencePage() {
  const [dashboard, setDashboard] = useState(null);
  const [stockouts, setStockouts] = useState([]);
  const [reorders, setReorders] = useState([]);
  const [overstock, setOverstock] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [refreshVersion, setRefreshVersion] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');

    Promise.all([
      apiClient.get('/api/intelligence/dashboard', { signal: controller.signal }),
      apiClient.get('/api/intelligence/stockout', { signal: controller.signal }),
      apiClient.get('/api/intelligence/reorders', { signal: controller.signal }),
      apiClient.get('/api/intelligence/overstock', { signal: controller.signal }),
    ]).then(([dashboardResponse, stockoutResponse, reorderResponse, overstockResponse]) => {
      setDashboard(dashboardResponse.data);
      setStockouts(stockoutResponse.data);
      setReorders(reorderResponse.data);
      setOverstock(overstockResponse.data);
    }).catch((requestError) => {
      if (!controller.signal.aborted) {
        setError(requestError.response?.data?.detail || 'Stock intelligence could not be loaded.');
      }
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false);
    });

    return () => controller.abort();
  }, [refreshVersion]);

  const riskCounts = dashboard?.stockoutRiskCounts || {};
  const totalRisked = riskLevels.reduce((sum, risk) => sum + (riskCounts[risk.toLowerCase()] || 0), 0);

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content">
        <header className="topbar">
          <div className="breadcrumb">
            <span>Workspace</span>
            <span className="breadcrumb-divider">/</span>
            <strong>Predictive Intelligence</strong>
          </div>
          <UserMenu />
        </header>

        <div className="intelligence-content">
          <section className="intelligence-heading">
            <div>
              <p className="product-eyebrow">INVENTORY PLANNING</p>
              <h1>Predictive Stock Intelligence</h1>
              <p className="products-description">
                Explainable demand-based estimates from recent stock movements and completed orders.
              </p>
            </div>
            <button
              className="product-secondary-button"
              type="button"
              disabled={loading}
              onClick={() => setRefreshVersion((value) => value + 1)}
            >
              {loading ? 'Refreshing…' : 'Refresh analysis'}
            </button>
          </section>

          {loading && (
            <div className="intelligence-state" role="status">
              <span className="loading-spinner" />
              Analyzing inventory demand…
            </div>
          )}
          {error && (
            <div className="intelligence-error" role="alert">
              <span>{error}</span>
              <button type="button" onClick={() => setRefreshVersion((value) => value + 1)}>
                Retry
              </button>
            </div>
          )}

          {!loading && !error && dashboard && (
            <>
              <section className="intelligence-metrics" aria-label="Prediction summary">
                <article className="intelligence-metric">
                  <span>Products analyzed</span><strong>{dashboard.totalProductsAnalyzed}</strong>
                </article>
                <article className="intelligence-metric intelligence-metric--critical">
                  <span>Critical stockout</span><strong>{dashboard.criticalStockoutCount}</strong>
                </article>
                <article className="intelligence-metric intelligence-metric--high">
                  <span>High stockout risk</span><strong>{dashboard.highRiskStockoutCount}</strong>
                </article>
                <article className="intelligence-metric intelligence-metric--reorder">
                  <span>Reorder recommendations</span><strong>{dashboard.reorderRecommendationsCount}</strong>
                </article>
                <article className="intelligence-metric intelligence-metric--overstock">
                  <span>Overstock products</span><strong>{dashboard.overstockProductsCount}</strong>
                </article>
              </section>

              <section className="intelligence-panel" aria-labelledby="risk-summary-title">
                <div className="intelligence-panel-heading">
                  <div>
                    <h2 id="risk-summary-title">Stockout risk summary</h2>
                    <p>Products grouped by estimated days until stockout</p>
                  </div>
                  <span className="intelligence-period">{dashboard.lookbackDays}-day demand window</span>
                </div>
                {totalRisked === 0 ? (
                  <div className="intelligence-empty">No products are available for stockout analysis.</div>
                ) : (
                  <div className="risk-chart" role="img" aria-label="Stockout risk counts by category">
                    {riskLevels.map((risk) => {
                      const count = riskCounts[risk.toLowerCase()] || 0;
                      const width = totalRisked ? `${(count / totalRisked) * 100}%` : '0%';
                      return (
                        <div className="risk-chart-row" key={risk}>
                          <span className={`risk-label risk-label--${risk.toLowerCase()}`}>{risk}</span>
                          <div className="risk-chart-track">
                            <span
                              className={`risk-chart-fill risk-chart-fill--${risk.toLowerCase()}`}
                              style={{ width }}
                            />
                          </div>
                          <strong>{count}</strong>
                        </div>
                      );
                    })}
                  </div>
                )}
              </section>

              <section className="intelligence-panel" aria-labelledby="stockout-title">
                <div className="intelligence-panel-heading">
                  <div><h2 id="stockout-title">Product stockout predictions</h2><p>Demand estimates with confidence and calculation details</p></div>
                  <span className="intelligence-count">{stockouts.length} products</span>
                </div>
                {stockouts.length === 0 ? <div className="intelligence-empty">No products found.</div> : (
                  <div className="intelligence-table-wrap">
                    <table className="intelligence-table">
                      <thead><tr><th>Product</th><th>Stock</th><th>Avg. demand / day</th><th>Days until stockout</th><th>Risk</th><th>Explanation</th></tr></thead>
                      <tbody>{stockouts.map((item) => (
                        <tr key={item.productId}>
                          <td><strong>{item.productName}</strong><small>{item.sku}</small></td>
                          <td>{item.currentStock}</td>
                          <td>{item.averageDailyDemand}</td>
                          <td>{item.daysUntilStockout == null ? 'Not estimated' : item.daysUntilStockout}</td>
                          <td><span className={`risk-label risk-label--${item.risk.toLowerCase()}`}>{item.risk}</span><small>{item.demandConfidence.replaceAll('_', ' ')}</small></td>
                          <td className="intelligence-explanation">{item.explanation}</td>
                        </tr>
                      ))}</tbody>
                    </table>
                  </div>
                )}
              </section>

              <section className="intelligence-panel" aria-labelledby="reorder-title">
                <div className="intelligence-panel-heading">
                  <div><h2 id="reorder-title">Reorder recommendations</h2><p>Lead-time and safety-stock calculations; configured fallback lead time: {dashboard.defaultLeadTimeDays} days</p></div>
                  <span className="intelligence-count">{reorders.length} recommendations</span>
                </div>
                {reorders.length === 0 ? <div className="intelligence-empty">No products currently meet the reorder point.</div> : (
                  <div className="intelligence-table-wrap">
                    <table className="intelligence-table">
                      <thead><tr><th>Product</th><th>Stock</th><th>Safety stock</th><th>Reorder point</th><th>Open order units</th><th>Recommended qty</th><th>Explanation</th></tr></thead>
                      <tbody>{reorders.map((item) => (
                        <tr key={item.productId}>
                          <td><strong>{item.productName}</strong><small>{item.sku}</small></td>
                          <td>{item.currentStock}</td>
                          <td>{item.safetyStock}</td>
                          <td>{item.reorderPoint}</td>
                          <td>{item.pendingOrConfirmedOrderQuantity}</td>
                          <td><strong className="recommendation-quantity">{item.recommendedOrderQuantity}</strong></td>
                          <td className="intelligence-explanation">{item.explanation}</td>
                        </tr>
                      ))}</tbody>
                    </table>
                  </div>
                )}
              </section>

              <section className="intelligence-panel" aria-labelledby="overstock-title">
                <div className="intelligence-panel-heading">
                  <div><h2 id="overstock-title">Overstock analysis</h2><p>Inventory above {overstock[0]?.thresholdDays ?? 90} days of expected demand</p></div>
                  <span className="intelligence-count">{overstock.length} products</span>
                </div>
                {overstock.length === 0 ? <div className="intelligence-empty">No overstock detected.</div> : (
                  <div className="intelligence-table-wrap">
                    <table className="intelligence-table">
                      <thead><tr><th>Product</th><th>On hand</th><th>Days of inventory</th><th>Target stock</th><th>Excess units</th><th>Severity</th><th>Explanation</th></tr></thead>
                      <tbody>{overstock.map((item) => (
                        <tr key={item.productId}>
                          <td><strong>{item.productName}</strong><small>{item.sku}</small></td>
                          <td>{item.currentStock}</td>
                          <td>{item.estimatedDaysOfInventory ?? 'No recorded demand'}</td>
                          <td>{item.targetStock}</td>
                          <td>{item.excessQuantity}</td>
                          <td><span className={`overstock-label overstock-label--${item.severity.toLowerCase()}`}>{item.severity}</span></td>
                          <td className="intelligence-explanation">{item.explanation}</td>
                        </tr>
                      ))}</tbody>
                    </table>
                  </div>
                )}
              </section>

              <p className="intelligence-footnote">
                Demand uses SALE movements; delivered order quantities are added only when not represented by a matching movement.
                Pending and confirmed quantities have already reduced current stock. Limited history is flagged in each prediction.
              </p>
            </>
          )}
        </div>
      </main>
    </div>
  );
}

export default StockIntelligencePage;
