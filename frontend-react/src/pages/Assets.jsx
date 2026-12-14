import { useEffect, useState } from 'react';
import { useSelector, useDispatch } from 'react-redux';
import { fetchPortfolioSummary, createAsset, updateAsset, deleteAsset } from '../features/portfolio/portfolioSlice';
import { PieChart, Pie, Cell, BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid, Legend } from 'recharts';
import { formatCurrency, formatPercent, formatTime, PRICE_SOURCE_LABELS } from '../format';

const PIE_COLORS = ['#1A73E8', '#137333', '#E37400', '#9334E6', '#12B5CB'];
const EMPTY_FORM = { symbol: '', name: '', type: 'STOCK', quantity: '', purchasePrice: '', currentPrice: '' };

const toForm = (asset) => ({
  symbol: asset.symbol,
  name: asset.name,
  type: asset.type,
  quantity: String(asset.quantity),
  purchasePrice: String(asset.purchasePrice),
  currentPrice: asset.priceSource === 'MANUAL' ? String(asset.currentPrice) : '',
});

const toRequest = (form) => ({
  ...form,
  currentPrice: form.currentPrice === '' ? null : form.currentPrice,
});

function Assets() {
  const dispatch = useDispatch();
  const { summary, assets, loading, error } = useSelector((state) => state.portfolio);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [formError, setFormError] = useState(null);

  useEffect(() => {
    dispatch(fetchPortfolioSummary());
  }, [dispatch]);

  const openForm = (asset) => {
    setEditing(asset ?? 'new');
    setForm(asset ? toForm(asset) : EMPTY_FORM);
    setFormError(null);
  };

  const closeForm = () => setEditing(null);

  const handleSubmit = async (e) => {
    e.preventDefault();
    const action = editing === 'new'
      ? createAsset(toRequest(form))
      : updateAsset({ id: editing.id, ...toRequest(form) });
    const result = await dispatch(action);
    if (result.error) {
      setFormError(result.payload);
    } else {
      closeForm();
    }
  };

  const handleDelete = (asset) => {
    if (window.confirm(`Remove ${asset.symbol} from your portfolio?`)) {
      dispatch(deleteAsset(asset.id));
    }
  };

  if (loading && assets.length === 0) {
    return (
      <div className="loading-container">
        <div className="loading-spinner" />
        <span className="loading-text">Loading assets...</span>
      </div>
    );
  }

  const pieData = Object.entries(summary?.allocationByType ?? {}).map(([name, value]) => ({ name, value }));
  const barData = assets.map((asset) => ({
    symbol: asset.symbol,
    'Cost basis': asset.costBasis,
    'Current value': asset.totalValue,
  }));
  const field = (name) => ({
    value: form[name],
    onChange: (e) => setForm({ ...form, [name]: e.target.value }),
  });

  return (
    <div className="animate-fade-in">
      <div className="page-header">
        <div>
          <h2 className="page-title">Your assets</h2>
          <p className="stat-label">Holdings are priced from the latest market quote when one is stored.</p>
        </div>
        <button className="btn btn-primary" onClick={() => openForm(null)}>+ Add asset</button>
      </div>

      {error && <div className="card form-error" role="alert">{error}</div>}

      {assets.length > 0 && (
        <div className="dashboard-grid" style={{ marginBottom: '1.5rem' }}>
          <div className="card">
            <h3 className="card-title" style={{ marginBottom: '1rem' }}>Allocation</h3>
            <div style={{ height: '250px' }}>
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={pieData} cx="50%" cy="50%" innerRadius={60} outerRadius={80} paddingAngle={5} dataKey="value">
                    {pieData.map((entry, index) => (
                      <Cell key={entry.name} fill={PIE_COLORS[index % PIE_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip formatter={(value) => formatCurrency(value)} />
                  <Legend />
                </PieChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="card">
            <h3 className="card-title" style={{ marginBottom: '1rem' }}>Cost basis and current value</h3>
            <div style={{ height: '250px' }}>
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={barData}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#E8EAED" />
                  <XAxis dataKey="symbol" tick={{ fill: '#70757A', fontSize: 12 }} axisLine={{ stroke: '#DADCE0' }} tickLine={false} />
                  <YAxis tick={{ fill: '#70757A', fontSize: 12 }} axisLine={false} tickLine={false} tickFormatter={(v) => `$${(v / 1000).toFixed(0)}k`} />
                  <Tooltip formatter={(value) => formatCurrency(value)} contentStyle={{ borderRadius: 8, border: '1px solid #DADCE0' }} />
                  <Legend />
                  <Bar dataKey="Cost basis" fill="#DADCE0" radius={[4, 4, 0, 0]} />
                  <Bar dataKey="Current value" fill="#1A73E8" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>
        </div>
      )}

      <div className="card" style={{ padding: 0, overflow: 'hidden' }}>
        {assets.length === 0 ? (
          <p className="stat-label" style={{ padding: '1rem' }}>No holdings yet. Add your first asset to get started.</p>
        ) : (
          <table className="data-table">
            <thead>
              <tr>
                <th>Asset</th>
                <th>Type</th>
                <th>Qty</th>
                <th>Avg cost</th>
                <th>Price</th>
                <th>Value</th>
                <th>Return</th>
                <th><span className="visually-hidden">Actions</span></th>
              </tr>
            </thead>
            <tbody>
              {assets.map((asset) => (
                <tr key={asset.id}>
                  <td>
                    <div className="asset-symbol">{asset.symbol}</div>
                    <div className="asset-name">{asset.name}</div>
                  </td>
                  <td><span className="type-badge">{asset.type}</span></td>
                  <td>{asset.quantity}</td>
                  <td>{formatCurrency(asset.purchasePrice)}</td>
                  <td>
                    <div>{formatCurrency(asset.currentPrice)}</div>
                    <div className="asset-name" title={asset.priceUpdatedAt ? `Updated ${formatTime(asset.priceUpdatedAt)}` : undefined}>
                      {PRICE_SOURCE_LABELS[asset.priceSource]}
                    </div>
                  </td>
                  <td style={{ fontWeight: 500, color: 'var(--text-primary)' }}>{formatCurrency(asset.totalValue)}</td>
                  <td>
                    <span className={`change-badge ${asset.profitLoss >= 0 ? 'positive' : 'negative'}`}>
                      {formatCurrency(asset.profitLoss)} ({formatPercent(asset.profitLossPercentage)})
                    </span>
                  </td>
                  <td style={{ textAlign: 'right', whiteSpace: 'nowrap' }}>
                    <button className="btn btn-ghost btn-sm" onClick={() => openForm(asset)} aria-label={`Edit ${asset.symbol}`}>
                      Edit
                    </button>
                    <button className="btn btn-ghost btn-sm" onClick={() => handleDelete(asset)} aria-label={`Remove ${asset.symbol}`}>
                      Remove
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {editing && (
        <div className="modal-overlay" onClick={closeForm}>
          <div className="modal-content" role="dialog" aria-modal="true" aria-labelledby="asset-form-title" onClick={(e) => e.stopPropagation()}>
            <h3 className="modal-title" id="asset-form-title">{editing === 'new' ? 'Add asset' : `Edit ${editing.symbol}`}</h3>
            <form onSubmit={handleSubmit}>
              <div className="form-row">
                <div className="form-group">
                  <label className="form-label" htmlFor="symbol">Symbol</label>
                  <input id="symbol" className="form-input" placeholder="AAPL" required {...field('symbol')} />
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="name">Name</label>
                  <input id="name" className="form-input" placeholder="Apple Inc." required {...field('name')} />
                </div>
              </div>
              <div className="form-group">
                <label className="form-label" htmlFor="type">Type</label>
                <select id="type" className="form-select" {...field('type')}>
                  <option value="STOCK">Stock</option>
                  <option value="ETF">ETF</option>
                  <option value="CRYPTO">Crypto</option>
                  <option value="BOND">Bond</option>
                  <option value="CASH">Cash</option>
                </select>
              </div>
              <div className="form-row">
                <div className="form-group">
                  <label className="form-label" htmlFor="quantity">Quantity</label>
                  <input id="quantity" className="form-input" type="number" step="any" min="0" placeholder="10" required {...field('quantity')} />
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="purchasePrice">Purchase price ($)</label>
                  <input id="purchasePrice" className="form-input" type="number" step="any" min="0" placeholder="150.00" required {...field('purchasePrice')} />
                </div>
              </div>
              <div className="form-group">
                <label className="form-label" htmlFor="currentPrice">Manual price ($, optional)</label>
                <input id="currentPrice" className="form-input" type="number" step="any" min="0"
                  placeholder="Used when no market quote is stored" {...field('currentPrice')} />
              </div>
              {formError && <p className="form-error" role="alert">{formError}</p>}
              <div className="modal-actions">
                <button type="button" className="btn btn-ghost" onClick={closeForm}>Cancel</button>
                <button type="submit" className="btn btn-primary">{editing === 'new' ? 'Add asset' : 'Save changes'}</button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}

export default Assets;
