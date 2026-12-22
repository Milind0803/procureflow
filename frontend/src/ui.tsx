import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from "react";
import { errorText, get, type Page } from "./api";

// ---------- toasts and confirmation ----------
type Toast = { id: number; text: string; bad: boolean };
type Ask = { title: string; body: string; input?: string; resolve: (v: string | null) => void };
const Ctx = createContext<{ toast: (t: string, bad?: boolean) => void; ask: (a: Omit<Ask, "resolve">) => Promise<string | null> }>(null!);

export function UiProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([]);
  const [dialog, setDialog] = useState<Ask | null>(null);
  const [value, setValue] = useState("");
  const toast = useCallback((text: string, bad = false) => {
    const id = Math.random();
    setToasts((t) => [...t, { id, text, bad }]);
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 4500);
  }, []);
  const ask = useCallback((a: Omit<Ask, "resolve">) => new Promise<string | null>((resolve) => {
    setValue("");
    setDialog({ ...a, resolve });
  }), []);
  const close = (v: string | null) => {
    dialog?.resolve(v);
    setDialog(null);
  };
  return (
    <Ctx.Provider value={{ toast, ask }}>
      {children}
      {dialog && (
        <div className="fixed inset-0 z-50 grid place-items-center bg-slate-900/40 p-4" role="dialog" aria-modal="true">
          <div className="card w-full max-w-md">
            <h2 className="text-lg font-semibold">{dialog.title}</h2>
            <p className="mt-1 text-sm text-slate-600">{dialog.body}</p>
            {dialog.input && <textarea autoFocus className="input mt-3" placeholder={dialog.input} maxLength={500} value={value} onChange={(e) => setValue(e.target.value)} />}
            <div className="mt-4 flex justify-end gap-2">
              <button className="btn-ghost" onClick={() => close(null)}>Cancel</button>
              <button className="btn" onClick={() => close(value)}>Confirm</button>
            </div>
          </div>
        </div>
      )}
      <div className="fixed bottom-4 right-4 z-[60] space-y-2" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`max-w-sm rounded-lg px-4 py-3 text-sm text-white shadow-lg ${t.bad ? "bg-rose-600" : "bg-slate-800"}`}>{t.text}</div>
        ))}
      </div>
    </Ctx.Provider>
  );
}
export const useUi = () => useContext(Ctx);

/** Runs a mutation with a busy flag and success or error toast. */
export function useAction() {
  const { toast } = useUi();
  const [busy, setBusy] = useState(false);
  const run = async (fn: () => Promise<unknown>, ok?: string) => {
    setBusy(true);
    try {
      await fn();
      if (ok) toast(ok);
    } catch (e) {
      toast(errorText(e), true);
    } finally {
      setBusy(false);
    }
  };
  return { busy, run };
}

export function useFetch<T>(url: string | null, params?: object) {
  const [data, setData] = useState<T>();
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(!!url);
  const [tick, setTick] = useState(0);
  const key = JSON.stringify(params ?? {});
  useEffect(() => {
    if (!url) return;
    let live = true;
    setLoading(true);
    get<T>(url, JSON.parse(key))
      .then((d) => live && (setData(d), setError("")))
      .catch((e) => live && setError(errorText(e)))
      .finally(() => live && setLoading(false));
    return () => { live = false; };
  }, [url, key, tick]);
  return { data, error, loading, reload: () => setTick((t) => t + 1), setData };
}

// ---------- presentation ----------
export const Header = ({ title, sub, children }: { title: string; sub?: string; children?: ReactNode }) => (
  <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
    <div>
      <h1 className="text-2xl font-semibold tracking-tight">{title}</h1>
      {sub && <p className="text-sm text-slate-500">{sub}</p>}
    </div>
    <div className="flex flex-wrap gap-2">{children}</div>
  </div>
);

export function State({ loading, error, empty, children }: { loading?: boolean; error?: string; empty?: boolean; children: ReactNode }) {
  if (error) return <div className="card text-sm text-rose-700" role="alert">{error}</div>;
  if (loading) return <div className="card animate-pulse text-sm text-slate-500">Loading…</div>;
  if (empty) return <div className="card text-center text-sm text-slate-500">Nothing here yet.</div>;
  return <>{children}</>;
}

const TONES: Record<string, string> = {
  APPROVED: "bg-emerald-100 text-emerald-800", COMPLETED: "bg-emerald-100 text-emerald-800", VALIDATED: "bg-emerald-100 text-emerald-800",
  SELECTED: "bg-emerald-100 text-emerald-800", ACTIVE: "bg-emerald-100 text-emerald-800", PUBLISHED: "bg-sky-100 text-sky-800",
  SENT_TO_SUPPLIER: "bg-sky-100 text-sky-800", PARTIALLY_DELIVERED: "bg-sky-100 text-sky-800",
  REJECTED: "bg-rose-100 text-rose-800", FLAGGED: "bg-rose-100 text-rose-800", HIGH: "bg-rose-100 text-rose-800", SUSPENDED: "bg-rose-100 text-rose-800",
  PENDING: "bg-amber-100 text-amber-800", PENDING_APPROVAL: "bg-amber-100 text-amber-800", PENDING_REVIEW: "bg-amber-100 text-amber-800", MEDIUM: "bg-amber-100 text-amber-800",
};
export const Badge = ({ value }: { value: string }) => (
  <span className={`inline-block whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium ${TONES[value] ?? "bg-slate-100 text-slate-700"}`}>{value.replaceAll("_", " ")}</span>
);

export function Table<T>({ rows, columns }: { rows: T[]; columns: [string, (r: T) => ReactNode][] }) {
  if (!rows.length) return <State empty>{null}</State>;
  return (
    <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white">
      <table className="w-full">
        <thead className="border-b border-slate-200 bg-slate-50">
          <tr>{columns.map(([h]) => <th key={h} className="th">{h}</th>)}</tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {rows.map((r, i) => (
            <tr key={(r as { id?: number }).id ?? i} className="hover:bg-slate-50">
              {columns.map(([h, cell]) => <td key={h} className="td">{cell(r)}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** Server-side search, status filter, sorting and pagination. */
export function PagedTable<T>({ url, columns, statuses, search, sorts, version = 0 }: {
  url: string; columns: [string, (r: T) => ReactNode][]; statuses?: string[]; search?: string;
  sorts?: [string, string][]; version?: number;
}) {
  const [page, setPage] = useState(0);
  const [q, setQ] = useState("");
  const [status, setStatus] = useState("");
  const [sort, setSort] = useState("id,desc");
  const { data, loading, error } = useFetch<Page<T>>(url, { page, sort, q: q || undefined, status: status || undefined, v: version });
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap gap-2">
        {search && <input className="input max-w-xs" placeholder={search} value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} />}
        {statuses && (
          <select className="input max-w-52" aria-label="Status" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
            <option value="">All statuses</option>
            {statuses.map((s) => <option key={s} value={s}>{s.replaceAll("_", " ")}</option>)}
          </select>
        )}
        {sorts && (
          <select className="input max-w-52" aria-label="Sort" value={sort} onChange={(e) => { setSort(e.target.value); setPage(0); }}>
            <option value="id,desc">Newest first</option>
            {sorts.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        )}
      </div>
      <State loading={loading && !data} error={error}>{data && <Table rows={data.items} columns={columns} />}</State>
      {data && data.totalPages > 1 && (
        <div className="flex items-center justify-end gap-3 text-sm">
          <button className="btn-ghost" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
          <span>Page {page + 1} of {data.totalPages}</span>
          <button className="btn-ghost" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
        </div>
      )}
    </div>
  );
}

export const Field = ({ label, error, children }: { label: string; error?: string; children: ReactNode }) => (
  <label className="block text-sm">
    <span className="mb-1 block font-medium text-slate-700">{label}</span>
    {children}
    {error && <span className="mt-1 block text-xs text-rose-600">{error}</span>}
  </label>
);

export const Info = ({ label, children }: { label: string; children: ReactNode }) => (
  <div><dt className="text-xs uppercase tracking-wide text-slate-500">{label}</dt><dd className="mt-0.5 text-sm font-medium">{children}</dd></div>
);
