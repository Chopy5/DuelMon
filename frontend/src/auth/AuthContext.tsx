import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { clearTokens, getRefreshToken, hasRefreshToken, onSessionExpired, refreshSession, setTokens } from '../api/client';
import { authApi, meApi } from '../api/endpoints';
import type { MyTrainerResponse, RegisterRequest } from '../api/types';

type Status = 'loading' | 'authenticated' | 'anonymous';

interface AuthApi {
  status: Status;
  me: MyTrainerResponse | null;
  expired: boolean; // la sesión caducó sola (no fue un logout)
  login: (identifier: string, password: string) => Promise<void>;
  register: (data: RegisterRequest) => Promise<void>;
  logout: () => Promise<void>;
  setMe: (me: MyTrainerResponse) => void;
  forget: () => void; // tras borrar la cuenta: limpiar sin llamar a logout
}

const AuthContext = createContext<AuthApi | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<Status>(() => (hasRefreshToken() ? 'loading' : 'anonymous'));
  const [me, setMeState] = useState<MyTrainerResponse | null>(null);
  const [expired, setExpired] = useState(false);

  const setMe = useCallback(
    (value: MyTrainerResponse) => {
      setMeState(value);
      queryClient.setQueryData(['me'], value);
    },
    [queryClient],
  );

  // Fin de sesión: tokens fuera, caché fuera
  const reset = useCallback(
    (wasExpired: boolean) => {
      clearTokens();
      setMeState(null);
      setExpired(wasExpired);
      setStatus('anonymous');
      queryClient.clear();
    },
    [queryClient],
  );

  // El cliente HTTP avisa cuando ni el refresh funciona (caducado, revocado o cuenta borrada)
  useEffect(() => {
    onSessionExpired(() => reset(true));
    return () => onSessionExpired(null);
  }, [reset]);

  // Al cargar la página: si hay refresh token, se recupera la sesión (refresh + /me)
  useEffect(() => {
    if (!hasRefreshToken()) return;
    let cancelled = false;
    (async () => {
      try {
        const ok = await refreshSession();
        if (!ok) {
          if (!cancelled) reset(true);
          return;
        }
        const profile = await meApi.get();
        if (!cancelled) {
          setMe(profile);
          setStatus('authenticated');
        }
      } catch {
        // API caída: se queda fuera de sesión pero se conserva el refresh token para el siguiente intento
        if (!cancelled) {
          setMeState(null);
          setStatus('anonymous');
        }
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [reset, setMe]);

  const login = useCallback(
    async (identifier: string, password: string) => {
      const tokens = await authApi.login({ identifier: identifier.trim(), password });
      setTokens(tokens);
      const profile = await meApi.get();
      setExpired(false);
      setMe(profile);
      setStatus('authenticated');
    },
    [setMe],
  );

  // El registro no devuelve tokens: se registra y a continuación se inicia sesión
  const register = useCallback(
    async (data: RegisterRequest) => {
      await authApi.register(data);
      await login(data.username, data.password);
    },
    [login],
  );

  const logout = useCallback(async () => {
    const refresh = getRefreshToken();
    if (refresh) {
      try {
        await authApi.logout(refresh);
      } catch {
        // Aunque falle (API caída), la sesión local se cierra igual
      }
    }
    reset(false);
  }, [reset]);

  const forget = useCallback(() => reset(false), [reset]);

  const value = useMemo<AuthApi>(
    () => ({ status, me, expired, login, register, logout, setMe, forget }),
    [status, me, expired, login, register, logout, setMe, forget],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthApi {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth fuera de AuthProvider');
  return ctx;
}
