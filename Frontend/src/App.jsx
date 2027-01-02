import { lazy, Suspense } from 'react';
import { BrowserRouter, Navigate, Outlet, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './auth/AuthContext.jsx';
import Dashboard from './pages/Dashboard.jsx';
import LoginPage from './pages/LoginPage.jsx';
import ProductsPage from './pages/ProductsPage.jsx';
import InventoryPage from './pages/InventoryPage.jsx';
import RegisterPage from './pages/RegisterPage.jsx';
import SuppliersPage from './pages/SuppliersPage.jsx';
import OrdersPage from './pages/OrdersPage.jsx';
import StockIntelligencePage from './pages/StockIntelligencePage.jsx';
import DemandForecastPage from './pages/DemandForecastPage.jsx';
import LandingPage from './pages/LandingPage.jsx';

const ReportsPage = lazy(() => import('./pages/ReportsPage.jsx'));
const SettingsPage = lazy(() => import('./pages/SettingsPage.jsx'));

function ProtectedRoutes() {
  const { isLoading, user } = useAuth();

  if (isLoading) {
    return (
      <main className="route-loading" role="status">
        <span className="loading-spinner" />
        Checking your session…
      </main>
    );
  }

  return user ? <Outlet /> : <Navigate to="/login" replace />;
}

function GuestRoutes() {
  const { isLoading, user } = useAuth();

  if (isLoading) {
    return (
      <main className="route-loading" role="status">
        <span className="loading-spinner" />
        Checking your session…
      </main>
    );
  }

  return user ? <Navigate to="/dashboard" replace /> : <Outlet />;
}

function ManagerRoutes() {
  const { user } = useAuth();
  const canAccessManagement = user.role === 'ADMIN' || user.role === 'MANAGER';
  return canAccessManagement ? <Outlet /> : <Navigate to="/dashboard" replace />;
}

function AppRoutes() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Routes>
          <Route element={<GuestRoutes />}>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
          </Route>
          <Route path="/" element={<LandingPage />} />
          <Route element={<ProtectedRoutes />}>
            <Route path="/dashboard" element={<Dashboard />} />
            <Route path="/products" element={<ProductsPage />} />
            <Route path="/inventory" element={<InventoryPage />} />
            <Route path="/suppliers" element={<SuppliersPage />} />
            <Route path="/orders" element={<OrdersPage />} />
            <Route path="/settings" element={<Suspense fallback={<main className="route-loading" role="status"><span className="loading-spinner" /> Loading settings…</main>}><SettingsPage /></Suspense>} />
            <Route element={<ManagerRoutes />}>
              <Route path="/intelligence" element={<StockIntelligencePage />} />
              <Route path="/intelligence/forecasting" element={<DemandForecastPage />} />
              <Route path="/reports" element={<Suspense fallback={<main className="route-loading" role="status"><span className="loading-spinner" /> Loading reports…</main>}><ReportsPage /></Suspense>} />
            </Route>
            <Route path="*" element={<Navigate to="/" replace />} />
          </Route>
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  );
}

function App() {
  return <AppRoutes />;
}

export default App;
