import { beforeEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { apiMock, problem } from '../test/mockApi';
import { renderWithStore } from '../test/render';
import Login from './Login';

vi.mock('../api', async () => ({ default: (await import('../test/mockApi')).apiMock }));

describe('Login', () => {
  beforeEach(() => vi.resetAllMocks());

  it('shows why sign-in failed', async () => {
    apiMock.post.mockRejectedValue(problem({ detail: 'Invalid username or password' }));
    renderWithStore(<Login />);

    await userEvent.type(screen.getByLabelText('Username'), 'demo');
    await userEvent.type(screen.getByLabelText('Password'), 'wrong-password');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid username or password');
  });

  it('registers a new account', async () => {
    apiMock.post.mockResolvedValue({ data: { token: 'jwt', username: 'newbie', expiresAt: '2999-01-01T00:00:00Z' } });
    const { store } = renderWithStore(<Login />);

    await userEvent.click(screen.getByRole('button', { name: /create an account/i }));
    await userEvent.type(screen.getByLabelText('Username'), 'newbie');
    await userEvent.type(screen.getByLabelText('Password'), 'long-enough');
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }));

    expect(apiMock.post).toHaveBeenCalledWith('/auth/register', { username: 'newbie', password: 'long-enough' });
    expect(store.getState().auth.username).toBe('newbie');
  });
});
