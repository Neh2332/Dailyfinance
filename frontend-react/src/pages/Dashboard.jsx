import { useEffect } from 'react';
import { useSelector, useDispatch } from 'react-redux';
import { fetchPortfolioSummary } from '../features/portfolio/portfolioSlice';
import { fetchMarketPrices } from '../features/market/marketSlice';
import { AreaChart, Area, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts';
import RefreshPricesButton from '../components/RefreshPricesButton';
import { formatCurrency, formatDay, formatPercent, formatTime } from '../format';

const ALLOCATION_COLORS = {
  STOCK: '#1A73E8',
  CRYPTO: '#9334E6',
  CASH: '#137333',
  ETF: '#E37400',
  BOND: '#12B5CB',
};

function Dashboard() {
  const dispatch = useDispatch();
  const { summary, error } = useSelector((state) => state.portfolio);
  const { prices, error: marketError } = useSelector((state) => state.market);

  useEffect(() => {
    dispatch(fetchPortfolioSummary());
    dispatch(fetchMarketPrices());
  }, [dispatch]);

  if (!summary) {
    return error ? (
      <div className="card form-error" role="alert">{error}</div>
    ) : (
      <div className="loading-container">
        <div className="loading-spinner" />
        <span className="loading-text">Loading your portfolio...</span>
      </div>
    );
  }

  const allocation = Object.entries(summary.allocationByType);
  const totalAllocation = allocation.reduce((total, [, value]) => total + value, 0);
  const gain = summary.totalProfitLoss >= 0;

  return (
    <div className="animate-fade-in">
      <div className="page-header">
        <h2 className="page-title">Overview</h2>
        <RefreshPricesButton />
      </div>

      {!summary.marketDataAvailable && (
        <div className="notice" role="status">
          Market data is unavailable right now, so holdings are valued at their manual or purchase prices.
        </div>
      )}

      <div className="stats-grid">
        <div className="card stat-card">
          <div className="card-title">Total net worth</div>
          <div className="card-value">{formatCurrency(summary.totalNetWorth)}</div>
          <div className="stat-label">Cost basis {formatCurrency(summary.totalCostBasis)}</div>
        </div>

        <div className="card stat-card">
          <div className="card-title">Total return</div>
          <div className="card-value" style={{ color: gain ? 'var(--accent-green)' : 'var(--accent-red)' }}>
            {gain ? '+' : ''}{formatCurrency(summary.totalProfitLoss)}
          </div>
          <span className={`change-badge ${gain ? 'positive' : 'negative'}`} style={{ marginTop: '4px' }}>
            {formatPercent(summary.totalProfitLossPercentage)}
          </span>
        </div>

        <div className="card stat-card">
          <div className="card-title">Holdings</div>
          <div className="card-value">{summary.assets.length}</div>
          <div className="stat-label">{allocation.length} asset classes</div>
        </div>
      </div>

      <div className="dashboard-grid">
        <div className="card">
          <div className="card-header">
            <span className="card-title">Value of current holdings, last 30 days</span>
          </div>
          <div className="chart-container">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={summary.history}>
                <defs>
                  <linearGradient id="colorValue" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#1A73E8" stopOpacity={0.15} />
                    <stop offset="95%" stopColor="#1A73E8" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid vertical={false} stroke="#E8EAED" strokeDasharray="3 3" />
                <XAxis
                  dataKey="date"
                  tickFormatter={formatDay}
                  tick={{ fill: '#70757A', fontSize: 11 }}
                  tickLine={false}
                  axisLine={{ stroke: '#DADCE0' }}
                  interval="preserveStartEnd"
                />
                <YAxis
                  tick={{ fill: '#70757A', fontSize: 11 }}
                  tickLine={false}
                  axisLine={false}
                  tickFormatter={(v) => `$${(v / 1000).toFixed(0)}k`}
                  domain={['auto', 'auto']}
                  width={45}
                />
                <Tooltip
                  contentStyle={{
                    background: '#FFFFFF',
                    border: '1px solid #DADCE0',
                    borderRadius: 8,
                    color: '#202124',
                    fontSize: 13,
                  }}
                  labelFormatter={formatDay}
                  formatter={(value) => [formatCurrency(value), 'Value']}
                />
                <Area type="monotone" dataKey="value" stroke="#1A73E8" strokeWidth={2} fill="url(#colorValue)" />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <span className="card-title">Latest prices</span>
          </div>
          {marketError && <p className="form-error" role="alert">{marketError}</p>}
          {!marketError && prices.length === 0 && (
            <p className="stat-label">No prices stored yet. Use Refresh prices to fetch them.</p>
          )}
          <ul className="market-ticker">
            {prices.slice(0, 6).map((quote) => (
              <li key={quote.symbol} className="ticker-item">
                <div>
                  <div className="ticker-symbol">{quote.symbol}</div>
                  <div className="ticker-name">{formatTime(quote.updatedAt)}</div>
                </div>
                <div className="ticker-price">
                  <div className="ticker-price-value">{formatCurrency(quote.price)}</div>
                  <span className={`change-badge ${quote.change >= 0 ? 'positive' : 'negative'}`}>
                    {formatPercent(quote.changePercent)}
                  </span>
                </div>
              </li>
            ))}
          </ul>
        </div>

        <div className="card full-width">
          <div className="card-header">
            <span className="card-title">Allocation</span>
          </div>
          <div className="allocation-bar">
            {allocation.map(([type, value]) => (
              <div
                key={type}
                className="allocation-segment"
                style={{
                  flex: totalAllocation > 0 ? value / totalAllocation : 0,
                  background: ALLOCATION_COLORS[type] ?? '#70757A',
                }}
              />
            ))}
          </div>
          <div className="allocation-legend">
            {allocation.map(([type, value]) => (
              <div key={type} className="legend-item">
                <div className="legend-dot" style={{ background: ALLOCATION_COLORS[type] ?? '#70757A' }} />
                <span style={{ fontWeight: 500 }}>{type}</span>
                <span>
                  {formatCurrency(value)} ({totalAllocation > 0 ? ((value / totalAllocation) * 100).toFixed(1) : 0}%)
                </span>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}

export default Dashboard;
