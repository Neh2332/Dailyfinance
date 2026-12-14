import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiMock, problem } from '../../test/mockApi';
import { createStore } from '../../store';
import { loadSession, login, logout, register, STORAGE_KEY } from './authSlice';

vi.mock('../../api', async () => ({ default: (await import('../../test/mockApi')).apiMock }));

const future = new Date(Date.now() + 3_600_000).toISOString();

describe('authSlice', () => {
  beforeEach(() => vi.resetAllMocks());

  it('stores the session after a successful login', async () => {
    apiMock.post.mockResolvedValue({ data: { token: 'jwt', username: 'demo', expiresAt: future } });
    const store = createStore();

    await store.dispatch(login({ username: 'demo', password: 'secret-pass' }));

    expect(apiMock.post).toHaveBeenCalledWith('/auth/login', { username: 'demo', password: 'secret-pass' });
    expect(store.getState().auth).toMatchObject({ token: 'jwt', username: 'demo', error: null });
    expect(JSON.parse(localStorage.getItem(STORAGE_KEY)).token).toBe('jwt');
  });

  it('shows the problem detail when login fails', async () => {
    apiMock.post.mockRejectedValue(problem({ status: 401, detail: 'Invalid username or password' }));
    const store = createStore();

    await store.dispatch(login({ username: 'demo', password: 'wrong-pass' }));

    expect(store.getState().auth).toMatchObject({ token: null, error: 'Invalid username or password' });
    expect(localStorage.getItem(STORAGE_KEY)).toBeNull();
  });

  it('lists field errors when registration is rejected', async () => {
    apiMock.post.mockRejectedValue(problem({ errors: { password: 'size must be between 8 and 72' } }));
    const store = createStore();

    await store.dispatch(register({ username: 'new', password: 'short' }));

    expect(store.getState().auth.error).toBe('password size must be between 8 and 72');
  });

  it('ignores an expired stored session', () => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ token: 'old', username: 'demo', expiresAt: '2020-01-01T00:00:00Z' }));

    expect(loadSession()).toBeNull();
  });

  it('clears the session and cached data on logout', () => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ token: 'jwt', username: 'demo', expiresAt: future }));
    const store = createStore({
      auth: { token: 'jwt', username: 'demo', submitting: false, error: null },
      portfolio: { summary: { totalNetWorth: 10 }, assets: [{ id: 1 }], loading: false, error: null },
    });

    store.dispatch(logout());

    expect(store.getState().auth.token).toBeNull();
    expect(store.getState().portfolio.assets).toEqual([]);
    expect(localStorage.getItem(STORAGE_KEY)).toBeNull();
  });
});
