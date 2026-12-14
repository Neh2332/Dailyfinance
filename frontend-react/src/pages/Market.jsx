import { useEffect } from 'react';
import { useSelector, useDispatch } from 'react-redux';
import { fetchMarketPrices } from '../features/market/marketSlice';
import RefreshPricesButton from '../components/RefreshPricesButton';
import { formatCurrency, formatPercent, formatTime } from '../format';

const volume = new Intl.NumberFormat('en-US', { notation: 'compact' });

function Market() {
  const dispatch = useDispatch();
  const { prices, loading, error } = useSelector((state) => state.market);

  useEffect(() => {
    dispatch(fetchMarketPrices());
  }, [dispatch]);

  return (
    <div className="animate-fade-in">
      <div className="page-header">
        <div>
          <h2 className="page-title">Market prices</h2>
          <p className="stat-label">
            Daily quotes from Yahoo Finance, fetched by the price Lambda for the symbols you hold.
          </p>
        </div>
        <RefreshPricesButton />
      </div>

      {error && <div className="card form-error" role="alert">{error}</div>}

      {!error && prices.length === 0 && !loading && (
        <div className="card stat-label">No prices stored yet. Use Refresh prices to fetch them.</div>
      )}

      {prices.length > 0 && (
        <div className="card" style={{ padding: 0, overflow: 'hidden' }}>
          <table className="data-table">
            <thead>
              <tr>
                <th>Symbol</th>
                <th>Type</th>
                <th>Price</th>
                <th>Previous close</th>
                <th>Change</th>
                <th>Volume</th>
                <th>Updated</th>
              </tr>
            </thead>
            <tbody>
              {prices.map((quote) => (
                <tr key={quote.symbol}>
                  <td><span className="asset-symbol">{quote.symbol}</span></td>
                  <td><span className="type-badge">{quote.type}</span></td>
                  <td style={{ fontWeight: 500, color: 'var(--text-primary)' }}>{formatCurrency(quote.price)}</td>
                  <td>{formatCurrency(quote.previousClose)}</td>
                  <td>
                    <span className={`change-badge ${quote.change >= 0 ? 'positive' : 'negative'}`}>
                      {formatPercent(quote.changePercent)}
                    </span>
                  </td>
                  <td>{volume.format(quote.volume)}</td>
                  <td>{formatTime(quote.updatedAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}

export default Market;
