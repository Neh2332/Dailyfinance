import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiMock, problem } from '../../test/mockApi';
import { createStore } from '../../store';
import { createAsset, deleteAsset, updateAsset } from './portfolioSlice';

vi.mock('../../api', async () => ({ default: (await import('../../test/mockApi')).apiMock }));

const apple = { id: 1, symbol: 'AAPL', quantity: 10, totalValue: 1500 };
const summary = (assets) => ({ totalNetWorth: 1500, assets, allocationByType: {}, history: [] });

function storeWith(assets) {
  return createStore({ portfolio: { summary: summary(assets), assets, loading: false, error: null } });
}

describe('portfolioSlice', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    apiMock.get.mockResolvedValue({ data: summary([apple]) });
  });

  it('adds a created asset and reloads the summary', async () => {
    apiMock.post.mockResolvedValue({ data: apple });
    const store = storeWith([]);

    await store.dispatch(createAsset({ symbol: 'AAPL', quantity: '10' }));

    expect(apiMock.post).toHaveBeenCalledWith('/assets', { symbol: 'AAPL', quantity: '10' });
    expect(apiMock.get).toHaveBeenCalledWith('/portfolio/summary');
    expect(store.getState().portfolio.assets).toEqual([apple]);
  });

  it('replaces an updated asset', async () => {
    const updated = { ...apple, quantity: 12 };
    apiMock.put.mockResolvedValue({ data: updated });
    apiMock.get.mockResolvedValue({ data: summary([updated]) });
    const store = storeWith([apple]);

    await store.dispatch(updateAsset({ id: 1, symbol: 'AAPL', quantity: '12' }));

    expect(apiMock.put).toHaveBeenCalledWith('/assets/1', { symbol: 'AAPL', quantity: '12' });
    expect(store.getState().portfolio.assets[0].quantity).toBe(12);
  });

  it('removes a deleted asset', async () => {
    apiMock.delete.mockResolvedValue({});
    apiMock.get.mockResolvedValue({ data: summary([]) });
    const store = storeWith([apple]);

    await store.dispatch(deleteAsset(1));

    expect(apiMock.delete).toHaveBeenCalledWith('/assets/1');
    expect(store.getState().portfolio.assets).toEqual([]);
  });

  it('returns the validation message when a change is rejected', async () => {
    apiMock.put.mockRejectedValue(problem({ errors: { quantity: 'must be greater than 0' } }));
    const store = storeWith([apple]);

    const result = await store.dispatch(updateAsset({ id: 1, quantity: '-1' }));

    expect(result.payload).toBe('quantity must be greater than 0');
    expect(apiMock.get).not.toHaveBeenCalled();
    expect(store.getState().portfolio.assets).toEqual([apple]);
  });
});
