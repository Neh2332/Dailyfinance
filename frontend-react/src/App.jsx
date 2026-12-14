import { Routes, Route, NavLink, Navigate } from 'react-router-dom';
import { lazy, Suspense } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { logout } from './features/auth/authSlice';
import Login from './pages/Login';

const Dashboard = lazy(() => import('./pages/Dashboard'));
const Assets = lazy(() => import('./pages/Assets'));
const Market = lazy(() => import('./pages/Market'));

function App() {
  const dispatch = useDispatch();
  const { token, username } = useSelector((state) => state.auth);

  if (!token) {
    return <Login />;
  }

  return (
    <div className="app-container">
      <header className="app-header">
        <div className="app-logo">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
            <rect width="24" height="24" rx="4" fill="#1A73E8"/>
            <path d="M7 17V13L11 15L17 7" stroke="white" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"/>
          </svg>
          <h1>Daily Finance</h1>
        </div>

        <nav className="app-nav">
          <NavLink to="/" end className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            Dashboard
          </NavLink>
          <NavLink to="/assets" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            Assets
          </NavLink>
          <NavLink to="/market" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            Market
          </NavLink>
        </nav>

        <div className="app-user">
          <span>{username}</span>
          <button className="btn btn-ghost btn-sm" onClick={() => dispatch(logout())}>Sign out</button>
        </div>
      </header>

      <main className="main-content">
        <Suspense
          fallback={
            <div className="loading-container">
              <div className="loading-spinner" />
              <span className="loading-text">Loading...</span>
            </div>
          }
        >
          <Routes>
            <Route path="/" element={<Dashboard />} />
            <Route path="/assets" element={<Assets />} />
            <Route path="/market" element={<Market />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </Suspense>
      </main>
    </div>
  );
}

export default App;
