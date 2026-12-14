import { createSlice, createAsyncThunk } from '@reduxjs/toolkit';
import api from '../../api';
import { errorMessage } from '../../errors';

export const STORAGE_KEY = 'dailyfinance.session';

export function loadSession(now = Date.now()) {
  try {
    const session = JSON.parse(localStorage.getItem(STORAGE_KEY));
    if (session?.token && Date.parse(session.expiresAt) > now) {
      return session;
    }
  } catch {
    localStorage.removeItem(STORAGE_KEY);
  }
  return null;
}

function authenticate(type, path) {
  return createAsyncThunk(type, async (credentials, { rejectWithValue }) => {
    try {
      const { data } = await api.post(path, credentials);
      const session = { token: data.token, username: data.username, expiresAt: data.expiresAt };
      localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
      return session;
    } catch (error) {
      return rejectWithValue(errorMessage(error, 'Could not sign in'));
    }
  });
}

export const login = authenticate('auth/login', '/auth/login');
export const register = authenticate('auth/register', '/auth/register');

const session = loadSession();

const authSlice = createSlice({
  name: 'auth',
  initialState: {
    token: session?.token ?? null,
    username: session?.username ?? null,
    submitting: false,
    error: null,
  },
  reducers: {
    signedOut: (state) => {
      state.token = null;
      state.username = null;
    },
  },
  extraReducers: (builder) => {
    for (const thunk of [login, register]) {
      builder
        .addCase(thunk.pending, (state) => {
          state.submitting = true;
          state.error = null;
        })
        .addCase(thunk.fulfilled, (state, action) => {
          state.submitting = false;
          state.token = action.payload.token;
          state.username = action.payload.username;
        })
        .addCase(thunk.rejected, (state, action) => {
          state.submitting = false;
          state.error = action.payload;
        });
    }
  },
});

export const { signedOut } = authSlice.actions;

export const logout = () => (dispatch) => {
  localStorage.removeItem(STORAGE_KEY);
  dispatch(signedOut());
};

export default authSlice.reducer;
