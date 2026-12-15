import type { ProblemDetail, TokenResponse } from './types';

// Base de la API. En desarrollo Vite reenvía /api a la API (ver vite.config.ts).
// Se puede cambiar con VITE_API_BASE (p. ej. http://localhost:8080/api/v1 si se sirve el front en otro sitio).
export const API_BASE: string = (import.meta.env.VITE_API_BASE as string | undefined) ?? '/api/v1';

const REFRESH_KEY = 'duelmon.refreshToken';

// ---------- Error de la API ----------
// Todo error de la API llega como ProblemDetail (application/problem+json) con type = urn:duelmon:error:<slug>.
export class ApiError extends Error {
  readonly status: number;
  readonly slug: string;
  readonly problem: ProblemDetail;
  readonly retryAfter: number | null;

  constructor(status: number, problem: ProblemDetail, retryAfter: number | null) {
    super(problem.detail || problem.title || `Error ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
    this.slug = (problem.type ?? '').replace('urn:duelmon:error:', '');
    this.retryAfter = retryAfter;
  }
}

// La API no responde (apagada, sin red, proxy sin destino...)
export class NetworkError extends Error {
  constructor() {
    super('No se puede conectar con la API de DuelMon. ¿Está arrancada en http://localhost:8080?');
    this.name = 'NetworkError';
  }
}

// ---------- Tokens ----------
// El access token (15 min) vive solo en memoria; el refresh token (7 días) en localStorage para sobrevivir a F5.
let accessToken: string | null = null;
let sessionExpiredHandler: (() => void) | null = null;

function readRefresh(): string | null {
  try {
    return localStorage.getItem(REFRESH_KEY);
  } catch {
    return null;
  }
}

function writeRefresh(token: string | null) {
  try {
    if (token) localStorage.setItem(REFRESH_KEY, token);
    else localStorage.removeItem(REFRESH_KEY);
  } catch {
    // Navegador sin almacenamiento (modo privado estricto): la sesión dura lo que la pestaña
  }
}

export function setTokens(tokens: TokenResponse) {
  accessToken = tokens.accessToken;
  writeRefresh(tokens.refreshToken);
}

export function clearTokens() {
  accessToken = null;
  writeRefresh(null);
}

export function hasRefreshToken(): boolean {
  return readRefresh() !== null;
}

export function getRefreshToken(): string | null {
  return readRefresh();
}

// El AuthProvider se apunta aquí para enterarse de que la sesión ha caducado del todo
export function onSessionExpired(handler: (() => void) | null) {
  sessionExpiredHandler = handler;
}

// ---------- Refresh de un solo vuelo ----------
// El refresh token rota: si dos peticiones reciben 401 a la vez, solo una puede refrescar.
// Las demás esperan a esa misma promesa (si no, la segunda usaría un token ya consumido -> 401 -> fuera de sesión).
let refreshInFlight: Promise<boolean> | null = null;

export function refreshSession(): Promise<boolean> {
  if (!refreshInFlight) {
    refreshInFlight = doRefresh().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

async function doRefresh(): Promise<boolean> {
  const used = readRefresh();
  if (!used) return false;
  try {
    const tokens = await rawRequest<TokenResponse>('POST', '/auth/refresh', { refreshToken: used });
    setTokens(tokens);
    return true;
  } catch (e) {
    // Otra pestaña puede haber rotado el token mientras tanto: si hay uno distinto, se prueba una vez con él
    const current = readRefresh();
    if (e instanceof ApiError && e.status === 401 && current && current !== used) {
      try {
        const tokens = await rawRequest<TokenResponse>('POST', '/auth/refresh', { refreshToken: current });
        setTokens(tokens);
        return true;
      } catch {
        // sigue abajo
      }
    }
    if (e instanceof ApiError && e.status === 401) {
      clearTokens();
    }
    if (e instanceof NetworkError) throw e;
    return false;
  }
}

// ---------- Peticiones ----------
type Query = Record<string, string | number | boolean | null | undefined>;

export interface RequestOptions {
  query?: Query;
  body?: unknown;
  auth?: boolean; // por defecto true: manda Authorization y reintenta tras refrescar si hay 401
}

function buildUrl(path: string, query?: Query): string {
  let url = API_BASE + path;
  if (query) {
    const params = new URLSearchParams();
    for (const [k, v] of Object.entries(query)) {
      if (v !== undefined && v !== null && v !== '') params.set(k, String(v));
    }
    const qs = params.toString();
    if (qs) url += '?' + qs;
  }
  return url;
}

async function rawRequest<T>(method: string, path: string, body?: unknown, query?: Query, token?: string | null): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json, application/problem+json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers['Authorization'] = `Bearer ${token}`;

  let response: Response;
  try {
    response = await fetch(buildUrl(path, query), {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new NetworkError();
  }

  // 202 (acción de combate) y 204 (borrados, logout, sin combate activo...) no llevan cuerpo
  if (response.status === 204 || response.status === 202) {
    return undefined as T;
  }

  const text = await response.text();
  let data: unknown = undefined;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = undefined;
    }
  }

  if (!response.ok) {
    // El proxy de Vite responde 502/504 sin JSON cuando la API está apagada
    if ((response.status === 502 || response.status === 504) && data === undefined) {
      throw new NetworkError();
    }
    const problem: ProblemDetail =
      data && typeof data === 'object' ? (data as ProblemDetail) : { status: response.status, title: response.statusText };
    const retry = response.headers.get('Retry-After');
    throw new ApiError(response.status, problem, retry ? Number(retry) : null);
  }

  return data as T;
}

export async function request<T>(method: string, path: string, options: RequestOptions = {}): Promise<T> {
  const auth = options.auth ?? true;
  if (!auth) {
    return rawRequest<T>(method, path, options.body, options.query, null);
  }

  // Tras un F5 no hay access token en memoria: se obtiene uno antes de la primera petición
  if (!accessToken && hasRefreshToken()) {
    await refreshSession();
  }

  try {
    return await rawRequest<T>(method, path, options.body, options.query, accessToken);
  } catch (e) {
    if (!(e instanceof ApiError) || e.status !== 401) throw e;
    // Token caducado (15 min) o revocado: se refresca una vez y se repite la petición
    const ok = await refreshSession();
    if (!ok) {
      clearTokens();
      sessionExpiredHandler?.();
      throw e;
    }
    try {
      return await rawRequest<T>(method, path, options.body, options.query, accessToken);
    } catch (e2) {
      if (e2 instanceof ApiError && e2.status === 401) {
        // Ni con un token recién emitido: la cuenta ya no existe
        clearTokens();
        sessionExpiredHandler?.();
      }
      throw e2;
    }
  }
}

// Sin reintento ni refresh: para login, registro y logout
export function publicRequest<T>(method: string, path: string, body?: unknown, query?: Query): Promise<T> {
  return rawRequest<T>(method, path, body, query, null);
}
