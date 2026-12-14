import { useDispatch, useSelector } from 'react-redux';
import { refreshPrices } from '../features/market/marketSlice';

function RefreshPricesButton() {
  const dispatch = useDispatch();
  const { refreshing, refreshError } = useSelector((state) => state.market);

  return (
    <div className="refresh-control">
      <button className="btn btn-primary btn-sm" onClick={() => dispatch(refreshPrices())} disabled={refreshing}>
        {refreshing ? 'Fetching prices...' : 'Refresh prices'}
      </button>
      {refreshError && <span className="form-error" role="alert">{refreshError}</span>}
    </div>
  );
}

export default RefreshPricesButton;
