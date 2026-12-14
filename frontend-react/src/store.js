import { combineReducers, configureStore } from '@reduxjs/toolkit';
import authReducer from './features/auth/authSlice';
import portfolioReducer from './features/portfolio/portfolioSlice';
import marketReducer from './features/market/marketSlice';

const rootReducer = combineReducers({
  auth: authReducer,
  portfolio: portfolioReducer,
  market: marketReducer,
});

export function createStore(preloadedState) {
  return configureStore({
    reducer: (state, action) => rootReducer(action.type === 'auth/signedOut' ? { auth: state?.auth } : state, action),
    preloadedState,
  });
}

const store = createStore();

export default store;
