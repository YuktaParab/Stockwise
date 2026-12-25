import { useEffect, useMemo, useState } from 'react';
import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import apiClient from '../api/client.js';
import Sidebar from '../components/Sidebar.jsx';
import UserMenu from '../components/UserMenu.jsx';
import { buildForecastChartData, formatForecastNumber, formatForecastPercent } from '../utils/forecast.js';
import '../styles/intelligence.css';
import '../styles/forecasting.css';

function formatWeek(value) {
  return new Date(`${value}T00:00:00Z`).toLocaleDateString(undefined, {
    month: 'short',
    day: 'numeric',
    timeZone: 'UTC',
  });
}

function formatCurrency(value) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(value);
}

function DemandForecastPage() {
  const [mode, setMode] = useState('REAL');
  const [products, setProducts] = useState([]);
  const [selectedProductId, setSelectedProductId] = useState('');
  const [forecast, setForecast] = useState(null);
  const [productsLoading, setProductsLoading] = useState(true);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [refreshVersion, setRefreshVersion] = useState(0);
  const demoMode = mode === 'DEMO';

  useEffect(() => {
    const controller = new AbortController();
    setProductsLoading(true);
    setError('');
    apiClient.get(
      demoMode ? '/api/forecasting/demo/products' : '/api/forecasting/products',
      { signal: controller.signal },
    )
      .then(({ data }) => {
        setProducts(data);
        setSelectedProductId((current) => {
          if (data.some((product) => String(product.id) === String(current))) return current;
          return data.length ? String(data[0].id) : '';
        });
      })
      .catch((requestError) => {
        if (!controller.signal.aborted) {
          setProducts([]);
          setSelectedProductId('');
          setError(requestError.response?.data?.detail || 'Products could not be loaded.');
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setProductsLoading(false);
      });
    return () => controller.abort();
  }, [demoMode, refreshVersion]);

  useEffect(() => {
    if (!selectedProductId) {
      setForecast(null);
      setLoading(false);
      return undefined;
    }
    const controller = new AbortController();
    setForecast(null);
    setLoading(true);
    setError('');
    const forecastUrl = demoMode
      ? `/api/forecasting/demo/products/${selectedProductId}`
      : `/api/forecasting/products/${selectedProductId}`;
    apiClient.get(forecastUrl, {
      signal: controller.signal,
      timeout: 65000,
    })
      .then(({ data }) => setForecast(data))
      .catch((requestError) => {
        if (!controller.signal.aborted) {
          setError(requestError.response?.data?.detail || 'Demand forecasting could not be loaded.');
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [demoMode, selectedProductId, refreshVersion]);

  const chartData = useMemo(
    () => buildForecastChartData(forecast?.historicalDemand, forecast?.weeklyForecast),
    [forecast],
  );
  const metrics = forecast?.validationMetrics;
  const hasForecast = forecast?.forecastStatus === 'FORECAST_READY';

  function changeMode(nextMode) {
    if (nextMode === mode) return;
    setForecast(null);
    setSelectedProductId('');
    setError('');
    setMode(nextMode);
  }

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content">
        <header className="topbar">
          <div className="breadcrumb">
            <span>Workspace</span>
            <span className="breadcrumb-divider">/</span>
            <strong>Demand Forecasting</strong>
          </div>
          <UserMenu />
        </header>

        <div className="intelligence-content forecasting-content">
          <section className="intelligence-heading">
            <div>
              <p className="product-eyebrow">INTELLIGENT PLANNING</p>
              <h1>{demoMode ? 'Demand Forecasting · Demo Mode' : 'Demand Forecasting'}</h1>
              <p className="products-description">
                {demoMode
                  ? 'Explore reproducible synthetic demand scenarios without using or changing production demand.'
                  : 'Weekly fulfilled customer-order demand, evaluated chronologically against a moving-average baseline.'}
              </p>
            </div>
            <button
              className="product-secondary-button"
              type="button"
              disabled={productsLoading || loading}
              onClick={() => setRefreshVersion((value) => value + 1)}
            >
              {loading || productsLoading ? 'Refreshing…' : 'Refresh forecast'}
            </button>
          </section>

          <section className="forecast-mode-panel" aria-label="Forecast data mode">
            <span className="forecast-mode-label">Data mode</span>
            <div role="group" aria-label="Choose forecasting data mode">
              <button
                className={`forecast-mode-option${!demoMode ? ' is-selected' : ''}`}
                type="button"
                aria-pressed={!demoMode}
                onClick={() => changeMode('REAL')}
              >
                Real delivered demand
              </button>
              <button
                className={`forecast-mode-option${demoMode ? ' is-selected' : ''}`}
                type="button"
                aria-pressed={demoMode}
                onClick={() => changeMode('DEMO')}
              >
                Demo Mode
              </button>
            </div>
          </section>

          {demoMode && (
            <section className="forecast-demo-banner" role="note">
              <strong>DEMO / SYNTHETIC DATA</strong>
              <span>
                All historical demand, forecasts, model evaluation, and metrics shown in Demo Mode are synthetic.
                Existing catalog names and categories are used only as labels. No orders, order items, inventory,
                or stock movements are read or changed.
              </span>
            </section>
          )}

          <section className="forecast-selector-panel">
            <label htmlFor="forecast-product">Product</label>
            {productsLoading ? (
              <span className="forecast-muted" role="status">Loading products…</span>
            ) : products.length === 0 ? (
              <span className="forecast-muted">No products are available to forecast.</span>
            ) : (
              <select
                id="forecast-product"
                value={selectedProductId}
                onChange={(event) => setSelectedProductId(event.target.value)}
              >
                {products.map((product) => (
                  <option key={product.id} value={product.id}>
                    {product.productName} · {product.sku}
                  </option>
                ))}
              </select>
            )}
            {forecast && !demoMode && (
              <span className="forecast-stock">
                Unit price: <strong>{formatCurrency(forecast.unitPrice)}</strong>
                <span className="forecast-stock-divider">·</span>
                On hand: <strong>{forecast.currentStock}</strong>
              </span>
            )}
          </section>

          {loading && (
            <div className="intelligence-state" role="status">
              <span className="loading-spinner" />
              {demoMode ? 'Generating and evaluating synthetic demand…' : 'Evaluating delivered-order history…'}
            </div>
          )}
          {error && (
            <div className="intelligence-error" role="alert">
              <span>{error}</span>
              <button type="button" onClick={() => setRefreshVersion((value) => value + 1)}>Retry</button>
            </div>
          )}
          {!productsLoading && !loading && !error && products.length === 0 && (
            <div className="forecast-state">Add products before requesting a forecast.</div>
          )}

          {!loading && !error && forecast && (
            <>
              <section
                className={`forecast-notice${hasForecast ? '' : ' forecast-notice--limited'}`}
                role={hasForecast ? 'status' : 'alert'}
              >
                <strong>{hasForecast ? 'Forecast status' : 'Insufficient data'}</strong>
                <span>{forecast.message}</span>
              </section>

              <section className="forecast-metrics" aria-label="Forecast summary">
                <article className="intelligence-metric">
                  <span>{demoMode ? 'DEMO / SYNTHETIC DATA · Next 7 days' : 'Next 7 days'}</span>
                  <strong>{hasForecast ? formatForecastNumber(forecast.forecastNext7Days, ' units') : 'Unavailable'}</strong>
                </article>
                <article className="intelligence-metric">
                  <span>{demoMode ? 'DEMO / SYNTHETIC DATA · Next 30 days' : 'Next 30 days'}</span>
                  <strong>{hasForecast ? formatForecastNumber(forecast.forecastNext30Days, ' units') : 'Unavailable'}</strong>
                </article>
                {demoMode ? (
                  <>
                    <article className="intelligence-metric">
                      <span>DEMO / SYNTHETIC DATA · Pattern</span>
                      <strong>{forecast.syntheticPattern}</strong>
                    </article>
                    <article className="intelligence-metric">
                      <span>DEMO / SYNTHETIC DATA · Products used</span>
                      <strong>{forecast.syntheticProductCount}</strong>
                    </article>
                    <article className="intelligence-metric">
                      <span>DEMO / SYNTHETIC DATA · Seed</span>
                      <strong>{forecast.syntheticSeed}</strong>
                    </article>
                  </>
                ) : (
                  <>
                    <article className="intelligence-metric">
                      <span>Stockout risk</span>
                      <strong className="forecast-risk-value">{forecast.stockoutRisk.replaceAll('_', ' ')}</strong>
                    </article>
                    <article className="intelligence-metric">
                      <span>Days until stockout</span>
                      <strong>{formatForecastNumber(forecast.daysUntilStockout, ' days')}</strong>
                    </article>
                    <article className="intelligence-metric">
                      <span>Reorder recommendation</span>
                      <strong>{forecast.recommendedReorderQuantity == null
                        ? 'Unavailable'
                        : `${forecast.recommendedReorderQuantity} units`}</strong>
                    </article>
                  </>
                )}
              </section>

              <section className="intelligence-panel" aria-labelledby="forecast-chart-title">
                <div className="intelligence-panel-heading">
                  <div>
                    <h2 id="forecast-chart-title">
                      {demoMode
                        ? 'DEMO / SYNTHETIC DATA · Synthetic history and weekly forecast'
                        : 'Actual demand and weekly forecast'}
                    </h2>
                    <p>
                      {forecast.usableWeeks} usable weeks · {forecast.demandWeeks} weeks with
                      {' '}{demoMode ? 'synthetic demand' : 'delivered demand'}
                    </p>
                  </div>
                  <span className="forecast-model-badge">
                    {demoMode ? 'DEMO / SYNTHETIC DATA · ' : ''}{forecast.modelName.replaceAll('_', ' ')}
                  </span>
                </div>
                {chartData.length === 0 ? (
                  <div className="intelligence-empty">
                    {demoMode
                      ? 'No synthetic demand history is available for this product.'
                      : 'No delivered order-item history is available for this product.'}
                  </div>
                ) : (
                  <div
                    className="forecast-chart"
                    role="img"
                    aria-label={`Weekly ${demoMode ? 'synthetic historical demand and forecast' : 'actual demand and forecast'} chart`}
                  >
                    <ResponsiveContainer width="100%" height={320}>
                      <LineChart data={chartData} margin={{ top: 14, right: 18, left: 0, bottom: 4 }}>
                        <CartesianGrid strokeDasharray="3 3" vertical={false} />
                        <XAxis dataKey="weekStart" tickFormatter={formatWeek} minTickGap={24} />
                        <YAxis allowDecimals={false} />
                        <Tooltip
                          labelFormatter={(value) => `Week of ${formatWeek(value)}`}
                          formatter={(value, name) => [formatForecastNumber(value, ' units'), name]}
                        />
                        <Legend />
                        <Line
                          type="monotone"
                          dataKey="actualDemand"
                          name={demoMode ? 'Synthetic historical demand' : 'Actual fulfilled demand'}
                          stroke="#176b50"
                          strokeWidth={2}
                          dot={false}
                          connectNulls={false}
                        />
                        <Line
                          type="monotone"
                          dataKey="predictedDemand"
                          name={demoMode ? 'Synthetic forecast' : 'Forecast'}
                          stroke="#5278be"
                          strokeWidth={2}
                          strokeDasharray="6 4"
                          dot={{ r: 3 }}
                          connectNulls={false}
                        />
                      </LineChart>
                    </ResponsiveContainer>
                  </div>
                )}
              </section>

              <section className="forecast-detail-grid">
                <article className="intelligence-panel forecast-detail-panel">
                  <div className="intelligence-panel-heading">
                    <div>
                      <h2>{demoMode ? 'DEMO / SYNTHETIC DATA · Forecast evaluation' : 'Forecast quality'}</h2>
                      <p>
                        {demoMode ? 'Synthetic dataset · ' : ''}
                        Pooled chronological holdout, compared with a four-week moving average
                      </p>
                    </div>
                    <span className={`forecast-quality forecast-quality--${forecast.quality.toLowerCase()}`}>
                      {demoMode ? 'DEMO · ' : ''}{forecast.quality.replaceAll('_', ' ')}
                    </span>
                  </div>
                  <dl className="forecast-quality-list">
                    <div><dt>{demoMode ? 'DEMO / SYNTHETIC DATA · ' : ''}Selected model</dt><dd>{forecast.modelName.replaceAll('_', ' ')}</dd></div>
                    <div><dt>{demoMode ? 'DEMO / SYNTHETIC DATA · ' : ''}MAE</dt><dd>{formatForecastNumber(metrics?.mae, ' units')}</dd></div>
                    <div><dt>{demoMode ? 'DEMO / SYNTHETIC DATA · ' : ''}RMSE</dt><dd>{formatForecastNumber(metrics?.rmse, ' units')}</dd></div>
                    <div><dt>{demoMode ? 'DEMO / SYNTHETIC DATA · ' : ''}WAPE</dt><dd>{formatForecastPercent(metrics?.wape)}</dd></div>
                    <div><dt>{demoMode ? 'DEMO / SYNTHETIC DATA · ' : ''}Baseline MAE</dt><dd>{formatForecastNumber(metrics?.baselineMae, ' units')}</dd></div>
                    <div><dt>{demoMode ? 'DEMO / SYNTHETIC DATA · ' : ''}Random Forest MAE</dt><dd>{formatForecastNumber(metrics?.randomForestMae, ' units')}</dd></div>
                    {demoMode && (
                      <>
                        <div><dt>DEMO / SYNTHETIC DATA · Baseline RMSE</dt><dd>{formatForecastNumber(metrics?.baselineRmse, ' units')}</dd></div>
                        <div><dt>DEMO / SYNTHETIC DATA · Baseline WAPE</dt><dd>{formatForecastPercent(metrics?.baselineWape)}</dd></div>
                        <div><dt>DEMO / SYNTHETIC DATA · Random Forest RMSE</dt><dd>{formatForecastNumber(metrics?.randomForestRmse, ' units')}</dd></div>
                        <div><dt>DEMO / SYNTHETIC DATA · Random Forest WAPE</dt><dd>{formatForecastPercent(metrics?.randomForestWape)}</dd></div>
                      </>
                    )}
                    <div><dt>{demoMode ? 'DEMO / SYNTHETIC DATA · ' : ''}Validation samples</dt><dd>{metrics?.validationSamples ?? 'Unavailable'}</dd></div>
                  </dl>
                  {forecast.baselineFallback && (
                    <p className="forecast-footnote">
                      Baseline fallback is active; no validated Random Forest improvement is claimed.
                    </p>
                  )}
                </article>

                {demoMode ? (
                  <article className="intelligence-panel forecast-detail-panel forecast-demo-stock-note">
                    <h2>Live inventory estimates disabled</h2>
                    <p>
                      Demo demand is never applied to current stock, stockout risk, or reorder recommendations.
                      Return to Real delivered demand for live inventory assessments.
                    </p>
                  </article>
                ) : (
                  <article className="intelligence-panel forecast-detail-panel">
                    <div className="intelligence-panel-heading">
                      <div><h2>Stockout and reorder assessment</h2><p>Advisory only; inventory is never changed automatically</p></div>
                    </div>
                    <dl className="forecast-quality-list">
                      <div><dt>Estimated stockout date</dt><dd>{forecast.estimatedStockoutDate || 'Not estimated'}</dd></div>
                      <div><dt>Configured lead time</dt><dd>{forecast.defaultLeadTimeDays == null ? 'Unavailable' : `${forecast.defaultLeadTimeDays} days`}</dd></div>
                      <div><dt>Safety stock</dt><dd>{forecast.safetyStockUnits == null ? 'Unavailable' : `${forecast.safetyStockUnits} units`}</dd></div>
                      <div><dt>Reorder point</dt><dd>{forecast.reorderPointUnits == null ? 'Unavailable' : `${forecast.reorderPointUnits} units`}</dd></div>
                      <div><dt>Target stock</dt><dd>{forecast.targetStockUnits == null ? 'Unavailable' : `${forecast.targetStockUnits} units`}</dd></div>
                      <div><dt>Recommended reorder</dt><dd>{forecast.recommendedReorderQuantity == null
                        ? 'Unavailable'
                        : `${forecast.recommendedReorderQuantity} units`}</dd></div>
                    </dl>
                    <p className="forecast-footnote">{forecast.reorderExplanation}</p>
                  </article>
                )}
              </section>

              {demoMode ? (
                <p className="intelligence-footnote">
                  DEMO / SYNTHETIC DATA · {forecast.dataLabel}. Generated with reproducible seed {forecast.syntheticSeed}
                  {' '}across {forecast.syntheticProductCount} existing product profiles; no generated values are saved.
                  The metrics describe synthetic chronological validation only.
                </p>
              ) : (
                <p className="intelligence-footnote">
                  {forecast.demandDateLimitation} Only DELIVERED customer order items are used; CANCELLED,
                  PENDING, CONFIRMED, inventory movements, and Stock In transactions are excluded from demand.
                </p>
              )}
            </>
          )}
        </div>
      </main>
    </div>
  );
}

export default DemandForecastPage;
