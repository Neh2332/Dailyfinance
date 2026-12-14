import { createSlice, createAsyncThunk } from '@reduxjs/toolkit';
import api from '../../api';
import { errorMessage } from '../../errors';

export const fetchPortfolioSummary = createAsyncThunk(
  'portfolio/fetchSummary',
  async (_, { rejectWithValue }) => {
    try {
      const { data } = await api.get('/portfolio/summary');
      return data;
    } catch (error) {
      return rejectWithValue(errorMessage(error, 'Could not load your portfolio'));
    }
  }
);

function mutation(type, request, fallback) {
  return createAsyncThunk(type, async (arg, { dispatch, rejectWithValue }) => {
    try {
      const result = await request(arg);
      dispatch(fetchPortfolioSummary());
      return result;
    } catch (error) {
      return rejectWithValue(errorMessage(error, fallback));
    }
  });
}

export const createAsset = mutation(
  'portfolio/createAsset',
  async (asset) => (await api.post('/assets', asset)).data,
  'Could not add the asset'
);

export const updateAsset = mutation(
  'portfolio/updateAsset',
  async ({ id, ...asset }) => (await api.put(`/assets/${id}`, asset)).data,
  'Could not update the asset'
);

export const deleteAsset = mutation(
  'portfolio/deleteAsset',
  async (id) => {
    await api.delete(`/assets/${id}`);
    return id;
  },
  'Could not remove the asset'
);

const portfolioSlice = createSlice({
  name: 'portfolio',
  initialState: {
    summary: null,
    assets: [],
    loading: false,
    error: null,
  },
  reducers: {},
  extraReducers: (builder) => {
    builder
      .addCase(fetchPortfolioSummary.pending, (state) => {
        state.loading = true;
        state.error = null;
      })
      .addCase(fetchPortfolioSummary.fulfilled, (state, action) => {
        state.loading = false;
        state.summary = action.payload;
        state.assets = action.payload.assets;
      })
      .addCase(fetchPortfolioSummary.rejected, (state, action) => {
        state.loading = false;
        state.error = action.payload;
      })
      .addCase(createAsset.fulfilled, (state, action) => {
        state.assets.push(action.payload);
      })
      .addCase(updateAsset.fulfilled, (state, action) => {
        state.assets = state.assets.map((asset) => (asset.id === action.payload.id ? action.payload : asset));
      })
      .addCase(deleteAsset.fulfilled, (state, action) => {
        state.assets = state.assets.filter((asset) => asset.id !== action.payload);
      });
  },
});

export default portfolioSlice.reducer;
