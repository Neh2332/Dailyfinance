const currency = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' });
const dayLabel = new Intl.DateTimeFormat('en-US', { month: 'short', day: 'numeric', timeZone: 'UTC' });
const timeLabel = new Intl.DateTimeFormat('en-US', { dateStyle: 'medium', timeStyle: 'short' });

export const formatCurrency = (value) => currency.format(value ?? 0);

export const formatPercent = (value) =>
  value == null ? 'n/a' : `${value >= 0 ? '+' : ''}${Number(value).toFixed(2)}%`;

export const formatDay = (isoDate) => dayLabel.format(new Date(`${isoDate}T00:00:00Z`));

export const formatTime = (instant) => (instant ? timeLabel.format(new Date(instant)) : 'never');

export const PRICE_SOURCE_LABELS = {
  MARKET: 'Market',
  MANUAL: 'Manual',
  COST: 'At cost',
};

export const ASSET_TYPE_COLORS = {
  STOCK: '#1A73E8',
  ETF: '#E37400',
  CRYPTO: '#9334E6',
  BOND: '#12B5CB',
  CASH: '#137333',
};
