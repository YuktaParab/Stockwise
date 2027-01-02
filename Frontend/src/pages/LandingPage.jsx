import { useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import '../styles/landing.css';

function BrandMark({ compact = false }) {
  return (
    <span className={`landing-brand-mark${compact ? ' landing-brand-mark--compact' : ''}`} aria-hidden="true">
      <svg viewBox="0 0 40 40" fill="none">
        <path d="M10 13.5 20 8l10 5.5v13L20 32l-10-5.5v-13Z" />
        <path d="m10.5 13.8 9.5 5.4 9.5-5.4M20 19.5V31" />
      </svg>
    </span>
  );
}

function MiniChart() {
  return (
    <div className="mini-chart" role="img" aria-label="Inventory overview chart">
      <div className="mini-chart-grid" />
      <svg viewBox="0 0 320 115" preserveAspectRatio="none">
        <defs>
          <linearGradient id="landingChartFill" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="var(--landing-accent)" stopOpacity=".36" />
            <stop offset="100%" stopColor="var(--landing-accent)" stopOpacity="0" />
          </linearGradient>
        </defs>
        <path d="M0 92 C35 86 48 66 78 73 C112 82 120 48 154 54 C188 61 196 28 224 40 C252 52 274 20 320 25 L320 115 L0 115Z" fill="url(#landingChartFill)" />
        <path d="M0 92 C35 86 48 66 78 73 C112 82 120 48 154 54 C188 61 196 28 224 40 C252 52 274 20 320 25" fill="none" stroke="var(--landing-accent)" strokeWidth="3" strokeLinecap="round" />
      </svg>
    </div>
  );
}

function PublicDashboard() {
  return (
    <div className="public-dashboard" aria-label="Static StockWise dashboard preview">
      <div className="public-dashboard-sidebar">
        <BrandMark compact />
        {[0, 1, 2, 3, 4].map((item) => <span className={`public-side-line${item === 0 ? ' is-active' : ''}`} key={item} />)}
      </div>
      <div className="public-dashboard-main">
        <div className="public-dashboard-top">
          <span>Inventory overview</span>
          <div><i /><i /><i /></div>
        </div>
        <div className="public-metrics">
          <div><span>Total products</span><strong>1,284</strong><small>+8.2%</small></div>
          <div><span>Stock value</span><strong>$842K</strong><small>+12.4%</small></div>
          <div><span>Low stock</span><strong>18</strong><small className="amber">Needs review</small></div>
          <div><span>Pending orders</span><strong>36</strong><small>24 in transit</small></div>
        </div>
        <div className="public-dashboard-grid">
          <article className="public-chart-card">
            <div className="public-card-head"><span>Inventory overview</span><b>Last 30 days</b></div>
            <MiniChart />
          </article>
          <article className="public-distribution-card">
            <div className="public-card-head"><span>Stock health</span><b>Live</b></div>
            <div className="public-donut"><div><strong>92%</strong><span>healthy</span></div></div>
          </article>
        </div>
        <div className="public-movement-row">
          <span><i className="movement-dot movement-dot--in" /> Wireless Scanner <b>+24</b></span>
          <span><i className="movement-dot movement-dot--out" /> Storage Cart <b>-8</b></span>
          <span><i className="movement-dot movement-dot--in" /> Safety Gloves <b>+42</b></span>
        </div>
      </div>
    </div>
  );
}

function LandingPage() {
  const { isLoading, user } = useAuth();
  const [scrolled, setScrolled] = useState(false);

  useEffect(() => {
    const handleScroll = () => setScrolled(window.scrollY > 24);
    handleScroll();
    window.addEventListener('scroll', handleScroll, { passive: true });
    return () => window.removeEventListener('scroll', handleScroll);
  }, []);

  if (isLoading) return <main className="route-loading" role="status"><span className="loading-spinner" /> Checking your session…</main>;
  if (user) return <Navigate to="/dashboard" replace />;

  return (
    <main className="landing-page">
      <nav className={`landing-nav${scrolled ? ' is-scrolled' : ''}`} aria-label="Landing navigation">
        <Link className="landing-brand" to="/" aria-label="StockWise home">
          <BrandMark />
          <span>StockWise</span>
        </Link>
        <div className="landing-nav-links">
          <a href="#home">Home</a>
          <a href="#features">Features</a>
          <a href="#solutions">Solutions</a>
          <a href="#about">About</a>
        </div>
        <div className="landing-nav-actions">
          <Link className="landing-sign-in" to="/login">Sign In</Link>
          <Link className="landing-nav-cta" to="/register">Get Started</Link>
        </div>
      </nav>

      <section className="landing-hero" id="home">
        <div className="landing-aurora" aria-hidden="true" />
        <div className="landing-grid" aria-hidden="true" />
        <div className="landing-orb landing-orb--one" aria-hidden="true" />
        <div className="landing-orb landing-orb--two" aria-hidden="true" />

        <div className="landing-hero-copy">
          <p className="landing-eyebrow"><span /> Inventory intelligence platform</p>
          <h1>Inventory<br />Intelligence,<br /><em>Reimagined.</em></h1>
          <p className="landing-description">A clearer, smarter way to run every part of your inventory.</p>
          <p className="landing-description landing-description--secondary">StockWise unites products, stock movements, suppliers, and demand insights in one intelligent workspace.</p>
          <div className="landing-hero-actions">
            <Link className="landing-primary" to="/register">Get Started <span>↗</span></Link>
            <a className="landing-secondary" href="#features">Explore Platform <span>↓</span></a>
          </div>
          <div className="landing-stats" aria-label="StockWise platform highlights">
            <div><strong>360°</strong><span>inventory visibility</span></div>
            <div><strong>Real time</strong><span>stock intelligence</span></div>
            <div><strong>One view</strong><span>built for better decisions</span></div>
          </div>
        </div>

        <div className="landing-hero-visual" aria-label="Animated 3D StockWise inventory preview">
          <div className="metal-ring metal-ring--outer" aria-hidden="true"><span /></div>
          <div className="metal-ring metal-ring--inner" aria-hidden="true" />
          <div className="ring-core" aria-hidden="true"><span /></div>
          <div className="floating-cube floating-cube--one" aria-hidden="true"><i /></div>
          <div className="floating-cube floating-cube--two" aria-hidden="true"><i /></div>
          <div className="floating-cube floating-cube--three" aria-hidden="true"><i /></div>
          <span className="particle particle--one" aria-hidden="true" />
          <span className="particle particle--two" aria-hidden="true" />
          <span className="particle particle--three" aria-hidden="true" />
          <PublicDashboard />
        </div>
      </section>

      <section className="landing-section landing-intelligence" id="features">
        <div className="landing-section-heading">
          <p><span /> Inventory Intelligence</p>
          <h2>One workspace.<br />Complete control.</h2>
        </div>
        <div className="feature-grid">
          {[
            ['01', 'Real-Time Inventory Tracking', 'Know what is available, reserved, and moving at every moment.'],
            ['02', 'Smart Stock Alerts', 'Spot low stock and critical thresholds before they interrupt operations.'],
            ['03', 'Demand Forecasting', 'Turn historical movement into clearer purchasing decisions.'],
            ['04', 'Supplier Management', 'Keep supplier information and replenishment relationships connected.'],
            ['05', 'Order Management', 'Follow each order from placement through fulfillment.'],
            ['06', 'Reports & Analytics', 'Turn inventory activity into concise, actionable performance views.'],
          ].map(([number, title, text]) => (
            <article className="feature-card" key={title}>
              <span className="feature-number">{number}</span>
              <div className="feature-icon" aria-hidden="true"><i /></div>
              <h3>{title}</h3>
              <p>{text}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="landing-section landing-preview" id="solutions">
        <div className="landing-preview-copy">
          <p className="landing-kicker"><span /> Command center</p>
          <h2>See the whole operation.<br />Act on what matters.</h2>
          <p>Designed to make complex inventory activity feel immediate and clear.</p>
          <ul>
            <li><i /> Inventory health in real time</li>
            <li><i /> Stock movements without guesswork</li>
            <li><i /> Low-stock alerts before disruption</li>
          </ul>
        </div>
        <div className="large-preview-shell"><PublicDashboard /></div>
      </section>

      <section className="landing-section forecast-section">
        <div className="forecast-card">
          <div className="forecast-copy">
            <p className="landing-kicker"><span /> Demand forecasting</p>
            <h2>Plan ahead with<br />quiet confidence.</h2>
            <p>Compare historical demand with forecasted requirements and recommended stock levels.</p>
            <div className="forecast-stat"><strong>94.8%</strong><span>Model confidence</span></div>
          </div>
          <div className="forecast-chart" role="img" aria-label="Historical and forecasted demand chart">
            <div className="forecast-legend"><span><i className="legend-history" /> Historical</span><span><i className="legend-forecast" /> Forecast</span></div>
            <svg viewBox="0 0 620 270" preserveAspectRatio="none">
              <g className="chart-grid-lines">
                <path d="M0 50H620M0 110H620M0 170H620M0 230H620" />
              </g>
              <path className="forecast-area" d="M0 220 C55 210 75 172 128 184 C182 196 202 132 260 146 C310 158 340 104 390 112 C440 120 455 68 510 82 C550 92 580 46 620 54 L620 270 L0 270Z" />
              <path className="forecast-history" d="M0 220 C55 210 75 172 128 184 C182 196 202 132 260 146 C310 158 340 104 390 112" />
              <path className="forecast-prediction" d="M390 112 C440 120 455 68 510 82 C550 92 580 46 620 54" />
              <line className="forecast-divider" x1="390" y1="38" x2="390" y2="250" />
            </svg>
          </div>
        </div>
      </section>

      <section className="landing-section how-section" id="about">
        <div className="landing-section-heading landing-section-heading--center">
          <p><span /> How it works</p>
          <h2>From inventory to insight.</h2>
        </div>
        <div className="steps-grid">
          {[
            ['1', 'Organize your products', 'Build a clean, connected inventory catalog.'],
            ['2', 'Track every stock movement', 'Record stock in, stock out, and transfers.'],
            ['3', 'Monitor inventory health', 'Understand availability and urgent thresholds.'],
            ['4', 'Make smarter purchasing', 'Use demand signals to plan replenishment.'],
          ].map(([step, title, text]) => (
            <article className="step-card" key={step}>
              <span>{step}</span>
              <h3>{title}</h3>
              <p>{text}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="landing-cta">
        <div className="landing-cta-orbit" aria-hidden="true" />
        <p>READY WHEN YOU ARE</p>
        <h2>Your Inventory Deserves Better.</h2>
        <Link className="landing-primary" to="/register">Get Started with StockWise <span>↗</span></Link>
      </section>

      <footer className="landing-footer">
        <div className="landing-footer-brand"><Link className="landing-brand" to="/"><BrandMark /><span>StockWise</span></Link><p>Inventory clarity for modern operations.</p></div>
        <div><strong>Product</strong><a href="#features">Features</a><a href="#solutions">Solutions</a></div>
        <div><strong>Account</strong><Link to="/login">Sign In</Link><Link to="/register">Get Started</Link></div>
        <div className="landing-footer-bottom"><span>© 2026 StockWise</span><span>Built for clear operations.</span></div>
      </footer>
    </main>
  );
}

export default LandingPage;
