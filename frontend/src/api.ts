import axios, { AxiosError } from "axios";

export type Role = "SUPER_ADMIN" | "PROCUREMENT_MANAGER" | "FINANCE_MANAGER" | "EMPLOYEE" | "SUPPLIER";
export type User = { id: number; email: string; fullName: string; status: string; roles: Role[]; createdAt: string };
export type Page<T> = { items: T[]; page: number; size: number; totalItems: number; totalPages: number };
export type Session = { accessToken: string; user: User };

// The access token lives only in memory; the refresh token is an HttpOnly cookie scripts cannot read.
let accessToken: string | null = null;
export const setToken = (t: string | null) => (accessToken = t);

export const http = axios.create({ baseURL: "/api/v1", withCredentials: true });
http.interceptors.request.use((c) => {
  if (accessToken) c.headers.Authorization = `Bearer ${accessToken}`;
  return c;
});

let pending: Promise<Session> | null = null;

/** One refresh at a time, across tabs too: a reused refresh token would end the session. */
export function refreshSession(): Promise<Session> {
  const call = async () => {
    const res = await axios.post<{ data: Session }>("/api/v1/auth/refresh", null, { withCredentials: true });
    setToken(res.data.data.accessToken);
    return res.data.data;
  };
  pending ??= (navigator.locks ? (navigator.locks.request("pf-refresh", call) as Promise<Session>) : call())
    .finally(() => (pending = null));
  return pending;
}

http.interceptors.response.use(undefined, async (error: AxiosError) => {
  const config = error.config as (typeof error.config & { retried?: boolean }) | undefined;
  if (error.response?.status === 401 && config && !config.retried && !config.url?.startsWith("/auth/")) {
    config.retried = true;
    try {
      await refreshSession();
    } catch {
      setToken(null);
      window.location.assign("/login");
      throw error;
    }
    return http(config);
  }
  throw error;
});

export function errorText(e: unknown): string {
  if (axios.isAxiosError(e)) {
    const body = e.response?.data as { message?: string; errors?: Record<string, string> } | undefined;
    if (body?.errors) return Object.entries(body.errors).map(([k, v]) => `${k}: ${v}`).join("; ");
    return body?.message ?? "Cannot reach the server";
  }
  return "Something went wrong";
}

export const get = async <T>(url: string, params?: object) => (await http.get<{ data: T }>(url, { params })).data.data;
export const post = async <T>(url: string, body?: unknown) => (await http.post<{ data: T }>(url, body ?? {})).data.data;
export const put = async <T>(url: string, body: unknown) => (await http.put<{ data: T }>(url, body)).data.data;
export const patch = async <T>(url: string, body: unknown) => (await http.patch<{ data: T }>(url, body)).data.data;
export const del = async (url: string) => void (await http.delete(url));

export async function download(url: string, fileName: string) {
  const res = await http.get(url, { responseType: "blob" });
  const link = document.createElement("a");
  link.href = URL.createObjectURL(res.data);
  link.download = fileName;
  link.click();
  URL.revokeObjectURL(link.href);
}

export const money = (v: number | null | undefined) =>
  v == null ? "-" : new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR" }).format(v);
export const date = (v: string | null | undefined) => (v ? new Date(v).toLocaleDateString("en-IN", { dateStyle: "medium" }) : "-");
export const dateTime = (v: string) => new Date(v).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" });
