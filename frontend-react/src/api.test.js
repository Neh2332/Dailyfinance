import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AxiosError } from 'axios';
import api, { connectStore } from './api';

describe('api interceptors', () => {
  let disconnect;
  let store;
  const signOut = () => ({ type: 'auth/signedOut' });

  beforeEach(() => {
    store = { getState: () => ({ auth: { token: 'jwt' } }), dispatch: vi.fn() };
    disconnect = connectStore(store, signOut);
  });

  afterEach(() => disconnect());

  const respondWith = (status) => (config) =>
    status < 400
      ? Promise.resolve({ data: {}, status, statusText: 'OK', headers: {}, config })
      : Promise.reject(new AxiosError('failed', 'ERR_BAD_REQUEST', config, null, { status, data: {}, headers: {}, config }));

  it('sends the bearer token', async () => {
    const response = await api.get('/assets', { adapter: respondWith(200) });

    expect(response.config.headers.Authorization).toBe('Bearer jwt');
  });

  it('signs out when the api rejects the token', async () => {
    await expect(api.get('/assets', { adapter: respondWith(401) })).rejects.toThrow();

    expect(store.dispatch).toHaveBeenCalledWith({ type: 'auth/signedOut' });
  });

  it('does not sign out when a login attempt fails', async () => {
    await expect(api.post('/auth/login', {}, { adapter: respondWith(401) })).rejects.toThrow();

    expect(store.dispatch).not.toHaveBeenCalled();
  });
});
