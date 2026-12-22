import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { date, download, http, money, post, put, type Page } from "../api";
import { useAuth } from "../auth";
import { Badge, Field, Header, Info, PagedTable, State, useAction, useFetch, useUi } from "../ui";

type Data = { invoiceNumber: string | null; supplierName: string | null; invoiceDate: string | null; dueDate: string | null; subtotal: number | null; taxAmount: number | null; totalAmount: number | null; poNumber: string | null; items: { description: string; quantity: number; unitPrice: number }[] };
type Anomaly = { type: string; severity: string; explanation: string; recommendedAction: string };
type Invoice = { id: number; supplier: string; status: string; extractionSource: string; fileName: string; data: Data; reviewComment: string | null; createdAt: string; anomalies: Anomaly[] };

export function Invoices() {
  const { has } = useAuth();
  const { busy, run } = useAction();
  const nav = useNavigate();
  const finance = has("SUPER_ADMIN", "FINANCE_MANAGER");
  const suppliers = useFetch<Page<{ id: number; companyName: string }>>(finance ? "/suppliers" : null, { status: "APPROVED", size: 100 });
  const [supplierId, setSupplierId] = useState("");
  const upload = (file?: File) => {
    if (!file) return;
    const body = new FormData();
    body.append("file", file);
    if (supplierId) body.append("supplierId", supplierId);
    run(async () => { const res = await http.post("/invoices/upload", body); nav(`/invoices/${res.data.data.id}`); }, "Invoice uploaded");
  };
  return (
    <>
      <Header title="Invoices" />
      {(finance || has("SUPPLIER")) && (
        <div className="card mb-4 flex flex-wrap items-center gap-3">
          <b className="text-sm">{busy ? "Uploading and reading…" : "Upload invoice (PDF, PNG or JPEG, max 5 MB)"}</b>
          {finance && (
            <select className="input w-64" aria-label="Supplier" value={supplierId} onChange={(e) => setSupplierId(e.target.value)}>
              <option value="">Choose supplier</option>
              {suppliers.data?.items.map((s) => <option key={s.id} value={s.id}>{s.companyName}</option>)}
            </select>
          )}
          <input type="file" accept=".pdf,.png,.jpg,.jpeg" disabled={busy || (finance && !supplierId)} onChange={(e) => { upload(e.target.files?.[0]); e.target.value = ""; }} className="text-sm" />
        </div>
      )}
      <PagedTable<Invoice> url="/invoices" search="Search invoice number" statuses={["PENDING_REVIEW", "FLAGGED", "VALIDATED", "APPROVED", "REJECTED"]}
        columns={[
          ["Invoice", (i) => <Link className="font-medium text-brand-600" to={`/invoices/${i.id}`}>{i.data.invoiceNumber ?? `Draft #${i.id}`}</Link>],
          ["Supplier", (i) => i.supplier], ["PO", (i) => i.data.poNumber ?? "-"], ["Total", (i) => money(i.data.totalAmount)],
          ["Date", (i) => date(i.data.invoiceDate)], ["Status", (i) => <Badge value={i.status} />],
        ]} />
    </>
  );
}

export function InvoiceDetail() {
  const { id } = useParams();
  const { has } = useAuth();
  const { ask } = useUi();
  const { busy, run } = useAction();
  const { data: inv, loading, error, reload } = useFetch<Invoice>(`/invoices/${id}`);
  const [summary, setSummary] = useState("");
  if (!inv) return <State loading={loading} error={error}>{null}</State>;
  const finance = has("SUPER_ADMIN", "FINANCE_MANAGER");
  const open = !["APPROVED", "REJECTED"].includes(inv.status);
  const decide = async (path: "approve" | "reject") => {
    const comment = await ask({ title: `${path === "approve" ? "Approve" : "Reject"} invoice?`, body: `${inv.data.invoiceNumber ?? ""} ${money(inv.data.totalAmount)}`, input: path === "approve" ? "Comment (required if flagged)" : "Reason (required)" });
    if (comment !== null) run(async () => { await post(`/invoices/${inv.id}/${path}`, { comment }); reload(); }, "Done");
  };
  return (
    <div className="space-y-4">
      <Header title={inv.data.invoiceNumber ?? `Invoice draft #${inv.id}`} sub={inv.supplier}>
        <button className="btn-ghost" onClick={() => run(() => download(`/invoices/${inv.id}/file`, inv.fileName))}>Download file</button>
        {finance && open && <>
          <button className="btn-ghost" disabled={busy} onClick={() => run(async () => { await post(`/invoices/${inv.id}/validate`); reload(); }, "Validation complete")}>Validate</button>
          <button className="btn" disabled={busy || inv.status === "PENDING_REVIEW"} onClick={() => decide("approve")}>Approve</button>
          <button className="btn-danger" disabled={busy} onClick={() => decide("reject")}>Reject</button>
        </>}
      </Header>
      <div className="card"><dl className="grid gap-4 sm:grid-cols-4">
        <Info label="Status"><Badge value={inv.status} /></Info><Info label="Captured by">{inv.extractionSource === "NONE" ? "Not extracted: enter manually" : inv.extractionSource}</Info>
        <Info label="PO number">{inv.data.poNumber ?? "-"}</Info><Info label="Total">{money(inv.data.totalAmount)}</Info>
        {inv.reviewComment && <Info label="Review comment">{inv.reviewComment}</Info>}
      </dl></div>
      {inv.anomalies.length > 0 && (
        <div className="card space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="font-semibold">Flags for human review</h2>
            <button className="btn-ghost" disabled={busy} onClick={() => run(async () => {
              const a = await post<{ aiSummary: string | null }>("/ai/invoice-analysis", { invoiceId: inv.id });
              setSummary(a.aiSummary ?? "AI summary is not available. The rule findings below are complete.");
            })}>Explain with AI</button>
          </div>
          {summary && <p className="whitespace-pre-wrap rounded-lg bg-brand-50 p-3 text-sm">{summary}</p>}
          {inv.anomalies.map((a, i) => (
            <div key={i} className="border-l-4 border-amber-400 pl-3 text-sm">
              <Badge value={a.severity} /> <b>{a.type.replaceAll("_", " ")}</b>
              <p>{a.explanation}</p><p className="text-slate-500">Next step: {a.recommendedAction}</p>
            </div>
          ))}
        </div>
      )}
      <Editor key={JSON.stringify(inv.data)} invoice={inv} editable={finance && open} reload={reload} />
    </div>
  );
}

function Editor({ invoice, editable, reload }: { invoice: Invoice; editable: boolean; reload: () => void }) {
  const { busy, run } = useAction();
  const [d, setD] = useState<Data>(invoice.data);
  const fields: [keyof Data, string, string][] = [["invoiceNumber", "Invoice number", "text"], ["supplierName", "Supplier name", "text"], ["poNumber", "PO number", "text"], ["invoiceDate", "Invoice date", "date"], ["dueDate", "Due date", "date"], ["subtotal", "Subtotal", "number"], ["taxAmount", "Tax amount", "number"], ["totalAmount", "Total amount", "number"]];
  const line = (i: number, patch: object) => setD({ ...d, items: d.items.map((x, j) => (j === i ? { ...x, ...patch } : x)) });
  return (
    <form className="card space-y-3" onSubmit={(e) => { e.preventDefault(); run(async () => { await put(`/invoices/${invoice.id}`, d); reload(); }, "Saved. Validate again."); }}>
      <h2 className="font-semibold">Invoice details</h2>
      <div className="grid gap-3 sm:grid-cols-3">
        {fields.map(([key, label, type]) => (
          <Field key={key} label={label}>
            <input className="input" type={type} step="0.01" disabled={!editable} value={(d[key] as string | number | null) ?? ""}
              onChange={(e) => setD({ ...d, [key]: e.target.value === "" ? null : type === "number" ? Number(e.target.value) : e.target.value })} />
          </Field>
        ))}
      </div>
      <p className="text-sm font-medium">Line items</p>
      {d.items.map((l, i) => (
        <div key={i} className="flex flex-wrap gap-2">
          <input className="input min-w-40 flex-1" aria-label="Description" required disabled={!editable} value={l.description} onChange={(e) => line(i, { description: e.target.value })} />
          <input className="input w-24" aria-label="Quantity" type="number" step="0.01" required disabled={!editable} value={l.quantity} onChange={(e) => line(i, { quantity: Number(e.target.value) })} />
          <input className="input w-32" aria-label="Unit price" type="number" step="0.01" required disabled={!editable} value={l.unitPrice} onChange={(e) => line(i, { unitPrice: Number(e.target.value) })} />
          {editable && <button type="button" className="btn-ghost" onClick={() => setD({ ...d, items: d.items.filter((_, j) => j !== i) })}>Remove</button>}
        </div>
      ))}
      {editable && <div className="flex gap-2">
        <button type="button" className="btn-ghost" onClick={() => setD({ ...d, items: [...d.items, { description: "", quantity: 1, unitPrice: 0 }] })}>Add line</button>
        <button className="btn" disabled={busy}>Save details</button>
      </div>}
    </form>
  );
}
