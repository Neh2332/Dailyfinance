import { useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { login, register } from '../features/auth/authSlice';

function Login() {
  const dispatch = useDispatch();
  const { submitting, error } = useSelector((state) => state.auth);
  const [mode, setMode] = useState('login');
  const [form, setForm] = useState({ username: '', password: '' });

  const handleSubmit = (e) => {
    e.preventDefault();
    dispatch(mode === 'login' ? login(form) : register(form));
  };

  return (
    <div className="login-page">
      <form className="card login-card" onSubmit={handleSubmit}>
        <h2 className="modal-title">{mode === 'login' ? 'Sign in to Daily Finance' : 'Create an account'}</h2>
        <div className="form-group">
          <label className="form-label" htmlFor="username">Username</label>
          <input id="username" className="form-input" autoComplete="username" value={form.username}
            onChange={(e) => setForm({ ...form, username: e.target.value })} required />
        </div>
        <div className="form-group">
          <label className="form-label" htmlFor="password">Password</label>
          <input id="password" className="form-input" type="password" minLength={8}
            autoComplete={mode === 'login' ? 'current-password' : 'new-password'} value={form.password}
            onChange={(e) => setForm({ ...form, password: e.target.value })} required />
        </div>
        {error && <p className="form-error" role="alert">{error}</p>}
        <button type="submit" className="btn btn-primary login-submit" disabled={submitting}>
          {mode === 'login' ? 'Sign in' : 'Create account'}
        </button>
        <button type="button" className="btn btn-ghost login-switch"
          onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
          {mode === 'login' ? 'New here? Create an account' : 'Have an account? Sign in'}
        </button>
      </form>
    </div>
  );
}

export default Login;
