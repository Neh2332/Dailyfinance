import { createSlice, createAsyncThunk } from '@reduxjs/toolkit';
import api from '../../api';
import { errorMessage } from '../../errors';
import { fetchPortfolioSummary } from '../portfolio/portfolioSlice';

const latestUpdate = (prices) => prices.reduce((latest, quote) => (quote.updatedAt > latest ? quote.updatedAt : latest), '');

const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

export const fetchMarketPrices = createAsyncThunk(
  'market/fetchPrices',
  async (_, { rejectWithValue }) => {
    try {
      const { data } = await api.get('/market/prices');
      return data;
    } catch (error) {
      return rejectWithValue(errorMessage(error, 'Could not load market prices'));
    }
  }
);

export const refreshPrices = createAsyncThunk(
  'market/refresh',
  async ({ intervalMs = 3000, attempts = 20 } = {}, { dispatch, getState, rejectWithValue }) => {
    const before = latestUpdate(getState().market.prices);
    let symbols;
    try {
      ({ data: { symbols } } = await api.post('/market/refresh'));
    } catch (error) {
      return rejectWithValue(errorMessage(error, 'Could not request new prices'));
    }
    if (symbols.length === 0) {
      return { symbols, updated: false };
    }
    for (let attempt = 0; attempt < attempts; attempt++) {
      await wait(intervalMs);
      const prices = await dispatch(fetchMarketPrices()).unwrap().catch(() => []);
      if (latestUpdate(prices) > before) {
        dispatch(fetchPortfolioSummary());
        return { symbols, updated: true };
      }
    }
    return rejectWithValue('Prices did not update in time. The price fetcher may be down.');
  }
);

const marketSlice = createSlice({
  name: 'market',
  initialState: {
    prices: [],
    loading: false,
    error: null,
    refreshing: false,
    refreshError: null,
  },
  reducers: {},
  extraReducers: (builder) => {
    builder
      .addCase(fetchMarketPrices.pending, (state) => {
        state.loading = true;
      })
      .addCase(fetchMarketPrices.fulfilled, (state, action) => {
        state.loading = false;
        state.error = null;
        state.prices = action.payload;
      })
      .addCase(fetchMarketPrices.rejected, (state, action) => {
        state.loading = false;
        state.error = action.payload;
      })
      .addCase(refreshPrices.pending, (state) => {
        state.refreshing = true;
        state.refreshError = null;
      })
      .addCase(refreshPrices.fulfilled, (state) => {
        state.refreshing = false;
      })
      .addCase(refreshPrices.rejected, (state, action) => {
        state.refreshing = false;
        state.refreshError = action.payload;
      });
  },
});

export default marketSlice.reducer;
