import { vi } from 'vitest';

export const apiMock = {
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  delete: vi.fn(),
};

export const problem = (data) => Object.assign(new Error('Request failed'), { response: { data } });
