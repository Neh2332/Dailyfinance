import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiMock } from '../../test/mockApi';
import { createStore } from '../../store';
import { refreshPrices } from './marketSlice';

vi.mock('../../api', async () => ({ default: (await import('../../test/mockApi')).apiMock }));

const quote = (updatedAt) => ({ symbol: 'AAPL', price: 300, updatedAt });
const OLD = '2026-12-14T10:00:00Z';
const NEW = '2026-12-14T15:00:00Z';

function storeWithPrices(prices) {
  return createStore({ market: { prices, loading: false, error: null, refreshing: false, refreshError: null } });
}

describe('refreshPrices', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    apiMock.post.mockResolvedValue({ data: { symbols: ['AAPL'] } });
  });

  it('polls until newer quotes arrive, then reloads the summary', async () => {
    apiMock.get.mockImplementation(async (path) => {
      if (path === '/portfolio/summary') {
        return { data: { assets: [] } };
      }
      return { data: apiMock.get.mock.calls.length < 3 ? [quote(OLD)] : [quote(NEW)] };
    });
    const store = storeWithPrices([quote(OLD)]);

    const result = await store.dispatch(refreshPrices({ intervalMs: 0 }));

    expect(result.payload).toEqual({ symbols: ['AAPL'], updated: true });
    expect(store.getState().market.prices).toEqual([quote(NEW)]);
    expect(store.getState().market.refreshing).toBe(false);
    expect(apiMock.get).toHaveBeenCalledWith('/portfolio/summary');
  });

  it('gives up after the last attempt', async () => {
    apiMock.get.mockResolvedValue({ data: [quote(OLD)] });
    const store = storeWithPrices([quote(OLD)]);

    await store.dispatch(refreshPrices({ intervalMs: 0, attempts: 2 }));

    expect(apiMock.get).toHaveBeenCalledTimes(2);
    expect(store.getState().market.refreshError).toMatch(/did not update in time/);
  });

  it('does not poll when there is nothing to price', async () => {
    apiMock.post.mockResolvedValue({ data: { symbols: [] } });
    const store = storeWithPrices([]);

    await store.dispatch(refreshPrices({ intervalMs: 0 }));

    expect(apiMock.get).not.toHaveBeenCalled();
    expect(store.getState().market.refreshError).toBeNull();
  });
});
