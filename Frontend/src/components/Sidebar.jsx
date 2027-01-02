import { Link, NavLink } from 'react-router-dom';
import { useState } from 'react';
import { useAuth } from '../auth/AuthContext.jsx';

const navigationItems = [
  { label: 'Dashboard', icon: 'dashboard', path: '/dashboard' },
  { label: 'Products', icon: 'products', path: '/products' },
  { label: 'Inventory', icon: 'inventory', path: '/inventory' },
  { label: 'Intelligence', icon: 'intelligence', path: '/intelligence', roles: ['ADMIN', 'MANAGER'] },
  { label: 'Demand Forecasting', icon: 'intelligence', path: '/intelligence/forecasting', roles: ['ADMIN', 'MANAGER'] },
  { label: 'Orders', icon: 'orders', path: '/orders' },
  { label: 'Suppliers', icon: 'suppliers', path: '/suppliers' },
  { label: 'Reports', icon: 'reports', path: '/reports', roles: ['ADMIN', 'MANAGER'] },
  { label: 'Settings', icon: 'settings', path: '/settings', separated: true },
];

const iconPaths = {
  dashboard: (
    <>
      <rect x="3.5" y="3.5" width="7" height="7" rx="1.5" />
      <rect x="13.5" y="3.5" width="7" height="4" rx="1.5" />
      <rect x="13.5" y="10.5" width="7" height="10" rx="1.5" />
      <rect x="3.5" y="13.5" width="7" height="7" rx="1.5" />
    </>
  ),
  products: (
    <>
      <path d="m12 3 8.5 4.5v9L12 21l-8.5-4.5v-9L12 3Z" />
      <path d="m3.8 7.7 8.2 4.5 8.2-4.5M12 12.2V21" />
    </>
  ),
  inventory: (
    <>
      <path d="M4 7.5h16M6 4h12l2 3.5v12a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 19.5v-12L6 4Z" />
      <path d="M9 11v3m6-3v3" />
    </>
  ),
  intelligence: (
    <>
      <path d="M4 17.5 9 12l3.5 3.5L20 7" />
      <path d="M14.5 7H20v5.5M4 21h16" />
    </>
  ),
  orders: (
    <>
      <path d="M5 4h14v16H5zM8 8h8M8 12h8M8 16h5" />
      <path d="m3 7 2-2m16 2-2-2" />
    </>
  ),
  suppliers: (
    <>
      <path d="M3 20h18M5 20V8l7-4 7 4v12M9 20v-6h6v6" />
      <path d="M8 9h.01M12 9h.01M16 9h.01" />
    </>
  ),
  reports: (
    <>
      <path d="M4 20V10m5 10V4m5 16v-7m5 7V7" />
      <path d="M2.5 20.5h19" />
    </>
  ),
  settings: (
    <>
      <circle cx="12" cy="12" r="3" />
      <path d="m19.4 15 .1.1 1.3 1-1.4 2.4-1.6-.6a8 8 0 0 1-1.7 1l-.3 1.7h-2.8l-.3-1.7a8 8 0 0 1-1.7-1l-1.6.6L8 16.1l1.3-1a7 7 0 0 1 0-2l-1.3-1L9.4 9.7l1.6.6a8 8 0 0 1 1.7-1L13 7.6h2.8l.3 1.7a8 8 0 0 1 1.7 1l1.6-.6 1.4 2.4-1.3 1a7 7 0 0 1-.1 1.9Z" />
    </>
  ),
};

function Sidebar() {
  const { user } = useAuth();
  const [collapsed, setCollapsed] = useState(false);
  const visibleItems = navigationItems.filter((item) => !item.roles || item.roles.includes(user.role));

  return (
    <aside className={`sidebar${collapsed ? ' is-collapsed' : ''}`}>
      <Link className="brand" to="/dashboard" aria-label="StockWise dashboard">
        <span className="brand-mark" aria-hidden="true">
          <svg viewBox="0 0 40 40" fill="none">
            <path d="M10 13.5 20 8l10 5.5v13L20 32l-10-5.5v-13Z" />
            <path d="m10.5 13.8 9.5 5.4 9.5-5.4M20 19.5V31" />
          </svg>
        </span>
        <span className="brand-name">StockWise</span>
      </Link>

      <div className="sidebar-section-label">WORKSPACE</div>
      <button className="sidebar-collapse" type="button" onClick={() => setCollapsed((value) => !value)} aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}>
        {collapsed ? '›' : '‹'}
      </button>
      <nav className="sidebar-nav" aria-label="Main navigation">
        {visibleItems.map((item) => (
          item.path ? (
            <NavLink
              className={({ isActive }) =>
                `nav-item${isActive ? ' is-active' : ''}${item.separated ? ' has-separator' : ''}`
              }
              to={item.path}
              key={item.label}
            >
              <svg
                className="nav-icon"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.7"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                {iconPaths[item.icon]}
              </svg>
              <span>{item.label}</span>
            </NavLink>
          ) : (
            <button
              className={`nav-item${item.separated ? ' has-separator' : ''}`}
              type="button"
              key={item.label}
              aria-disabled="true"
              title={`${item.label} — coming soon`}
              disabled
            >
              <svg
                className="nav-icon"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.7"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                {iconPaths[item.icon]}
              </svg>
              <span>{item.label}</span>
              <span className="nav-coming-soon">Soon</span>
            </button>
          )
        ))}
      </nav>

      <div className="sidebar-footer">
        <span className="sidebar-footer-dot" />
        <span>Inventory tools, made clear.</span>
      </div>
    </aside>
  );
}

export default Sidebar;
