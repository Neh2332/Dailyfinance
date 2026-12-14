import { beforeEach, describe, expect, it, vi } from 'vitest';
import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { apiMock, problem } from '../test/mockApi';
import { renderWithStore } from '../test/render';
import Assets from './Assets';

vi.mock('../api', async () => ({ default: (await import('../test/mockApi')).apiMock }));

const apple = {
  id: 1, symbol: 'AAPL', name: 'Apple Inc.', type: 'STOCK', quantity: 10, purchasePrice: 100,
  currentPrice: 150, priceSource: 'MARKET', priceUpdatedAt: '2026-12-14T15:00:00Z',
  costBasis: 1000, totalValue: 1500, profitLoss: 500, profitLossPercentage: 50,
};
const summary = { totalNetWorth: 1500, allocationByType: { STOCK: 1500 }, assets: [apple], history: [] };

describe('Assets', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    apiMock.get.mockResolvedValue({ data: summary });
  });

  it('lists holdings with where each price came from', async () => {
    renderWithStore(<Assets />);

    const row = (await screen.findByText('Apple Inc.')).closest('tr');
    expect(within(row).getByText('Market')).toBeInTheDocument();
    expect(within(row).getByText('$1,500.00')).toBeInTheDocument();
    expect(within(row).getByText('$500.00 (+50.00%)')).toBeInTheDocument();
  });

  it('edits a holding and sends amounts as strings', async () => {
    apiMock.put.mockResolvedValue({ data: { ...apple, quantity: 12 } });
    renderWithStore(<Assets />);

    await userEvent.click(await screen.findByRole('button', { name: 'Edit AAPL' }));
    const quantity = screen.getByLabelText('Quantity');
    expect(quantity).toHaveValue(10);
    await userEvent.clear(quantity);
    await userEvent.type(quantity, '12.5');
    await userEvent.click(screen.getByRole('button', { name: 'Save changes' }));

    expect(apiMock.put).toHaveBeenCalledWith('/assets/1', {
      symbol: 'AAPL', name: 'Apple Inc.', type: 'STOCK', quantity: '12.5', purchasePrice: '100', currentPrice: null,
    });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('keeps the form open and shows the api error', async () => {
    apiMock.post.mockRejectedValue(problem({ errors: { symbol: 'must be letters, digits, dots or dashes' } }));
    renderWithStore(<Assets />);

    await userEvent.click(await screen.findByRole('button', { name: '+ Add asset' }));
    await userEvent.type(screen.getByLabelText('Symbol'), 'BAD SYMBOL');
    await userEvent.type(screen.getByLabelText('Name'), 'Bad');
    await userEvent.type(screen.getByLabelText('Quantity'), '1');
    await userEvent.type(screen.getByLabelText('Purchase price ($)'), '1');
    await userEvent.click(screen.getByRole('button', { name: 'Add asset' }));

    expect(await within(screen.getByRole('dialog')).findByRole('alert'))
      .toHaveTextContent('symbol must be letters, digits, dots or dashes');
  });
});
