import { Link } from 'react-router-dom';

function BrandMark() {
  return (
    <span className="auth-brand-mark" aria-hidden="true">
      <svg viewBox="0 0 40 40" fill="none">
        <path d="M10 13.5 20 8l10 5.5v13L20 32l-10-5.5v-13Z" />
        <path d="m10.5 13.8 9.5 5.4 9.5-5.4M20 19.5V31" />
      </svg>
    </span>
  );
}

function AuthLayout({ children, eyebrow, title, description, footerText, footerLink, footerLinkText }) {
  return (
    <main className="auth-page">
      <section className="auth-visual" aria-label="StockWise inventory workspace preview">
        <Link className="auth-brand" to="/" aria-label="StockWise home">
          <BrandMark />
          <span>StockWise</span>
        </Link>
        <div className="auth-visual-copy">
          <p>CONTROL THE WORKSPACE</p>
          <h2>Every movement.<br />Every decision.<br /><em>Clearly in view.</em></h2>
        </div>
        <div className="auth-preview-window" aria-hidden="true">
          <div className="auth-preview-top"><i /><i /><i /></div>
          <div className="auth-preview-body">
            <span /><span /><span />
            <div className="auth-preview-chart"><i /><i /><i /><i /><i /></div>
          </div>
        </div>
        <div className="auth-visual-ring" aria-hidden="true" />
      </section>
      <section className="auth-card" aria-labelledby="auth-title">
        <Link className="auth-mobile-brand" to="/" aria-label="StockWise home">
          <BrandMark />
          <span>StockWise</span>
        </Link>
        <div className="auth-heading">
          <p className="auth-eyebrow">{eyebrow}</p>
          <h1 id="auth-title">{title}</h1>
          <p>{description}</p>
        </div>
        {children}
        <p className="auth-footer">{footerText} <Link to={footerLink}>{footerLinkText}</Link></p>
        <div className="auth-security-note">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.5"><rect x="4" y="8" width="12" height="9" rx="2"/><path d="M7 8V5.5a3 3 0 0 1 6 0V8m-3 4v1.5"/></svg>
          Your password is securely hashed before it is stored.
        </div>
      </section>
    </main>
  );
}

export default AuthLayout;
