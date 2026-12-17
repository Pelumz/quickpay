import React, { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Link, Navigate, Route, Routes } from 'react-router-dom';
import { PORTAL } from './api';
import { AuthProvider, useAuth } from './auth';
import { AcceptInvite, Forgot, Login, Signup } from './pages/Auth';
import { MerchantApp } from './pages/Merchant';
import { AdminApp } from './pages/Admin';
import { ApiCheckout, InvoicePay, LinkPay } from './pages/Checkout';
import './styles.css';

function Home() {
  const { user, ready } = useAuth();
  if (!ready) return null;
  if (PORTAL === 'checkout') return <Navigate to="/pay/ada-jollof" replace />;
  if (user) return <Navigate to={user.role === 'ADMIN' ? '/admin' : '/m'} replace />;
  if (PORTAL === 'merchant' || PORTAL === 'admin') return <Navigate to="/login" replace />;
  return (
    <div className="portal-pick">
      <div style={{ maxWidth: 900, width: '100%' }}>
        <div className="row" style={{ marginBottom: 20 }}>
          <img src="/mark.svg" width={40} />
          <h1>QuickPay</h1>
        </div>
        <div className="grid g3">
          <Link to="/login" className="card"><h3>Merchant dashboard</h3><p className="muted">Businesses collect payments, see settlements and pay out.</p></Link>
          <Link to="/login?admin=1" className="card"><h3>Admin console</h3><p className="muted">QuickPay ops: KYC, pricing, disputes, T+1 batch, system health.</p></Link>
          <Link to="/pay/ada-jollof" className="card"><h3>Customer checkout</h3><p className="muted">What a customer sees when paying a link or invoice.</p></Link>
        </div>
      </div>
    </div>
  );
}

function Guard({ admin, children }: { admin?: boolean; children: React.ReactElement }) {
  const { user, ready } = useAuth();
  if (!ready) return null;
  if (!user) return <Navigate to={admin ? '/login?admin=1' : '/login'} replace />;
  if (admin && user.role !== 'ADMIN') return <Navigate to="/m" replace />;
  if (!admin && user.role === 'ADMIN') return <Navigate to="/admin" replace />;
  return children;
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/login" element={<Login />} />
          <Route path="/signup" element={<Signup />} />
          <Route path="/forgot" element={<Forgot />} />
          <Route path="/accept-invite" element={<AcceptInvite />} />
          <Route path="/m/*" element={<Guard><MerchantApp /></Guard>} />
          <Route path="/admin/*" element={<Guard admin><AdminApp /></Guard>} />
          <Route path="/pay/:code" element={<LinkPay />} />
          <Route path="/invoice/:ref" element={<InvoicePay />} />
          <Route path="/checkout/:ref" element={<ApiCheckout />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  </StrictMode>,
);
