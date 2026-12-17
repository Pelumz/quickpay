export const BASE = (import.meta.env.VITE_API_BASE || 'http://localhost:8080').replace(/\/$/, '');
export const PORTAL = (import.meta.env.VITE_PORTAL || 'all') as 'all' | 'merchant' | 'admin' | 'checkout';

let token: string | null = localStorage.getItem('qp_token');

export function setToken(t: string | null) {
  token = t;
  if (t) localStorage.setItem('qp_token', t);
  else localStorage.removeItem('qp_token');
}

export function getToken() {
  return token;
}

export class ApiError extends Error {
  status: number;
  constructor(message: string, status: number) {
    super(message);
    this.status = status;
  }
}

export async function req<T = any>(method: string, path: string, body?: unknown, auth: string | null = token): Promise<T> {
  const headers: Record<string, string> = { 'Content-Type': 'application/json' };
  if (auth) headers.Authorization = `Bearer ${auth}`;
  let res: Response;
  try {
    res = await fetch(BASE + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    throw new ApiError('Cannot reach QuickPay. The service may be waking up, try again in a few seconds.', 0);
  }
  const text = await res.text();
  let data: any = text;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    /* csv or text */
  }
  if (res.status === 401 && auth && !path.includes('/auth/')) {
    setToken(null);
    window.dispatchEvent(new Event('qp-logout'));
  }
  if (!res.ok) throw new ApiError(data?.error || data?.message || `Request failed (${res.status})`, res.status);
  return data as T;
}

export const get = <T = any>(p: string) => req<T>('GET', p);
export const post = <T = any>(p: string, b: unknown = {}) => req<T>('POST', p, b);
export const put = <T = any>(p: string, b: unknown = {}) => req<T>('PUT', p, b);
export const del = <T = any>(p: string) => req<T>('DELETE', p);

export const S = {
  auth: '/auth-service/api/v1',
  identity: '/identity-service/api/v1',
  pay: '/payment-gateway/api/v1',
  settle: '/settlement-service/api/v1',
  va: '/virtual-account/api/v1',
  payout: '/payout-service/api/v1',
  invoice: '/invoicing-service/api/v1',
  dispute: '/dispute-service/api/v1',
  notify: '/notification-service/api/v1',
  role: '/role-access/api/v1',
  audit: '/audit-reporting/api/v1',
};

export async function download(path: string, name: string) {
  const res = await fetch(BASE + path, { headers: token ? { Authorization: `Bearer ${token}` } : {} });
  const blob = await res.blob();
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = name;
  a.click();
}

export function checkoutUrl(path: string) {
  const base = (import.meta.env.VITE_CHECKOUT_URL || window.location.origin).replace(/\/$/, '');
  return base + path;
}
