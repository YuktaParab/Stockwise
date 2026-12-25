import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import apiClient from '../api/client.js';

const TOKEN_KEY = 'stockwise_token';
const DEFAULT_PREFERENCES = {
  currencyCode: 'INR',
  dateDisplayFormat: 'DD_MM_YYYY',
  showHealthCards: true,
  showHealthDistribution: true,
};
const AuthContext = createContext(null);

function getStoredToken() {
  return window.sessionStorage.getItem(TOKEN_KEY);
}

function saveSession(authResponse) {
  window.sessionStorage.setItem(TOKEN_KEY, authResponse.token);
  return {
    token: authResponse.token,
    user: authResponse.user,
    isLoading: false,
  };
}

export function AuthProvider({ children }) {
  const [auth, setAuth] = useState(() => ({
    token: getStoredToken(),
    user: null,
    isLoading: true,
  }));
  const [preferences, setPreferences] = useState(DEFAULT_PREFERENCES);
  const [preferencesError, setPreferencesError] = useState('');
  const updateUser = useCallback((user) => {
    setAuth((current) => ({ ...current, user }));
  }, []);
  const updatePreferences = useCallback((nextPreferences) => {
    setPreferences(nextPreferences);
    setPreferencesError('');
  }, []);

  useEffect(() => {
    const handleUnauthorized = () => {
      setAuth({ token: null, user: null, isLoading: false });
    };
    window.addEventListener('stockwise:unauthorized', handleUnauthorized);

    if (!auth.token) {
      setAuth({ token: null, user: null, isLoading: false });
      return () => {
        window.removeEventListener('stockwise:unauthorized', handleUnauthorized);
      };
    }

    const controller = new AbortController();
    apiClient
      .get('/api/auth/me', { signal: controller.signal })
      .then(({ data }) => {
        setAuth({ token: auth.token, user: data, isLoading: false });
        return apiClient.get('/api/settings/preferences', { signal: controller.signal });
      })
      .then(({ data }) => {
        setPreferences(data);
        setPreferencesError('');
      })
      .catch((error) => {
        if (!controller.signal.aborted) {
          if (error.config?.url?.endsWith('/api/settings/preferences')) {
            setPreferencesError('Application preferences could not be loaded.');
          } else {
            window.sessionStorage.removeItem(TOKEN_KEY);
            setAuth({ token: null, user: null, isLoading: false });
          }
        }
      });

    return () => {
      controller.abort();
      window.removeEventListener('stockwise:unauthorized', handleUnauthorized);
    };
  }, []);

  const value = useMemo(
    () => ({
      ...auth,
      preferences,
      preferencesError,
      async login(credentials) {
        const { data } = await apiClient.post('/api/auth/login', credentials);
        setAuth(saveSession(data));
        setPreferences(DEFAULT_PREFERENCES);
        try {
          const preferencesResponse = await apiClient.get('/api/settings/preferences');
          setPreferences(preferencesResponse.data);
          setPreferencesError('');
        } catch {
          setPreferencesError('Application preferences could not be loaded.');
        }
      },
      async register(details) {
        const { data } = await apiClient.post('/api/auth/register', details);
        setAuth(saveSession(data));
        setPreferences(DEFAULT_PREFERENCES);
      },
      updateUser,
      updatePreferences,
      logout() {
        window.sessionStorage.removeItem(TOKEN_KEY);
        setAuth({ token: null, user: null, isLoading: false });
        setPreferences(DEFAULT_PREFERENCES);
        setPreferencesError('');
      },
    }),
    [auth, preferences, preferencesError, updateUser, updatePreferences],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider.');
  }
  return context;
}
