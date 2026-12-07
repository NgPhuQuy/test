import type { ApiErrorBody, AuthResponse } from './types';

export const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const AUTH_STORAGE_KEY = 'eeasyshopping_session_v1';

export class ApiError extends Error {
  status: number;
  code: string;
  timestamp?: string;

  constructor(status: number, code: string, message: string, timestamp?: string) {
    super(message);
    this.status = status;
    this.code = code;
    this.timestamp = timestamp;
  }
}

export function loadStoredSession(): AuthResponse | null {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) {
      return null;
    }
    return JSON.parse(raw) as AuthResponse;
  } catch {
    return null;
  }
}

export function saveStoredSession(session: AuthResponse | null): void {
  if (!session) {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    return;
  }
  localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(session));
}

let refreshInFlight: Promise<AuthResponse | null> | null = null;
let onSessionUpdated: ((session: AuthResponse | null) => void) | null = null;

export function registerSessionListener(listener: (session: AuthResponse | null) => void): void {
  onSessionUpdated = listener;
}

async function refreshSession(): Promise<AuthResponse | null> {
  if (refreshInFlight) {
    return refreshInFlight;
  }
  const current = loadStoredSession();
  if (!current?.refreshToken) {
    return null;
  }
  refreshInFlight = (async () => {
    try {
      const resp = await fetch(`${API_BASE_URL}/api/public/auth/refresh`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-Correlation-Id': crypto.randomUUID(),
        },
        body: JSON.stringify({ refreshToken: current.refreshToken }),
      });
      if (!resp.ok) {
        saveStoredSession(null);
        onSessionUpdated?.(null);
        return null;
      }
      const next = (await resp.json()) as AuthResponse;
      saveStoredSession(next);
      onSessionUpdated?.(next);
      return next;
    } catch {
      return null;
    } finally {
      refreshInFlight = null;
    }
  })();
  return refreshInFlight;
}

export interface RequestOptions extends Omit<RequestInit, 'body'> {
  body?: unknown;
  auth?: boolean;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { body, auth = true, headers: extraHeaders, ...rest } = options;

  const execute = async (tokenOverride?: string): Promise<Response> => {
    const headers = new Headers(extraHeaders);
    headers.set('X-Correlation-Id', crypto.randomUUID());

    const isFormData = typeof FormData !== 'undefined' && body instanceof FormData;
    if (!isFormData && body !== undefined && !headers.has('Content-Type')) {
      headers.set('Content-Type', 'application/json');
    }

    if (auth) {
      const token = tokenOverride ?? loadStoredSession()?.accessToken;
      if (token) {
        headers.set('Authorization', `Bearer ${token}`);
      }
    }

    return fetch(`${API_BASE_URL}${path}`, {
      ...rest,
      headers,
      body: isFormData ? (body as FormData) : body !== undefined ? JSON.stringify(body) : undefined,
    });
  };

  let resp = await execute();
  if (resp.status === 401 && auth && !path.startsWith('/api/public/')) {
    const refreshed = await refreshSession();
    if (refreshed?.accessToken) {
      resp = await execute(refreshed.accessToken);
    }
  }

  if (!resp.ok) {
    let errBody: Partial<ApiErrorBody> | null = null;
    try {
      errBody = (await resp.json()) as Partial<ApiErrorBody>;
    } catch {
      // Non-JSON error
    }
    throw new ApiError(
      resp.status,
      errBody?.error || 'HTTP_ERROR',
      errBody?.message || `Yêu cầu thất bại (HTTP ${resp.status}).`,
      errBody?.timestamp,
    );
  }

  if (resp.status === 204) {
    return undefined as T;
  }

  const text = await resp.text();
  if (!text) {
    return undefined as T;
  }
  return JSON.parse(text) as T;
}
