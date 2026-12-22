import { zodResolver } from "@hookform/resolvers/zod";
import { useState } from "react";
import { useFieldArray, useForm } from "react-hook-form";
import { Link, useNavigate, useParams } from "react-router-dom";
import { z } from "zod";
import { dateTime, del, money, post, put, type Page } from "../api";
import { useAuth } from "../auth";
import { Badge, Field, Header, Info, PagedTable, State, Table, useAction, useFetch, useUi } from "../ui";

type Summary = { id: number; title: string; budget: number | null; deadline: string; status: string; biddingClosed: boolean };
type Item = { id: number; itemName: string; quantity: number; unit: string };
type Rfq = Summary & { description: string; items: Item[]; invitations: { supplierId: number; companyName: string; submitted: boolean }[] };
type Quote = { id: number; rfqId: number; supplierId: number; supplierName: string; taxRate: number; subtotal: number; totalAmount: number; deliveryDays: number; warrantyMonths: number; notes: string; status: string; revision: number; items: { rfqItemId: number; unitPrice: number }[] };
type Comparison = { quotation: Quote; supplierRating: number; qualityScore: number; withinBudget: boolean; score: { score: number; priceScore: number; deliveryScore: number; qualityScore: number; ratingScore: number; warrantyScore: number } };

export function RfqList() {
  const { has } = useAuth();
  return (
    <>
      <Header title={has("SUPPLIER") ? "RFQ invitations" : "Requests for quotation"}>
        {has("SUPER_ADMIN", "PROCUREMENT_MANAGER") && <Link className="btn" to="/rfqs/new">Create RFQ</Link>}
      </Header>
      <PagedTable<Summary> url="/rfqs" search="Search title" statuses={["DRAFT", "PUBLISHED", "CLOSED", "AWARDED"]} sorts={[["deadline,asc", "Deadline soonest"]]}
        columns={[
          ["Title", (r) => <Link className="font-medium text-brand-600" to={`/rfqs/${r.id}`}>{r.title}</Link>],
          ...(has("SUPPLIER") ? [] : [["Budget", (r: Summary) => money(r.budget)] as [string, (r: Summary) => string]]),
          ["Deadline", (r) => dateTime(r.deadline)], ["Status", (r) => <Badge value={r.status} />],
        ]} />
    </>
  );
}

const schema = z.object({
  title: z.string().min(1, "Required").max(160),
  description: z.string().max(2000),
  budget: z.number({ error: "Enter a number" }).positive("Must be positive"),
  deadline: z.string().refine((v) => new Date(v).getTime() > Date.now(), "Choose a future time"),
  items: z.array(z.object({ itemName: z.string().min(1, "Required"), quantity: z.number({ error: "Number" }).int().positive(), unit: z.string().min(1) })).min(1),
});
type Form = z.infer<typeof schema>;

const localInput = (iso: string) => new Date(new Date(iso).getTime() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 16);

export function RfqForm() {
  const { id } = useParams();
  const existing = useFetch<Rfq>(id ? `/rfqs/${id}` : null);
  if (id && !existing.data) return <State loading={existing.loading} error={existing.error}>{null}</State>;
  return <RfqFields rfq={existing.data} />;
}

function RfqFields({ rfq }: { rfq?: Rfq }) {
  const nav = useNavigate();
  const { busy, run } = useAction();
  const f = useForm<Form>({
    resolver: zodResolver(schema),
    defaultValues: rfq
      ? { title: rfq.title, description: rfq.description ?? "", budget: rfq.budget!, deadline: localInput(rfq.deadline), items: rfq.items }
      : { description: "", items: [{ itemName: "", quantity: 1, unit: "pcs" }] },
  });
  const items = useFieldArray({ control: f.control, name: "items" });
  const e = f.formState.errors;
  return (
    <>
      <Header title={rfq ? "Edit RFQ" : "Create RFQ"} />
      <form className="card space-y-4" onSubmit={f.handleSubmit((v) => run(async () => {
        const body = { ...v, deadline: new Date(v.deadline).toISOString() };
        const saved = rfq ? await put<Rfq>(`/rfqs/${rfq.id}`, body) : await post<Rfq>("/rfqs", body);
        nav(`/rfqs/${saved.id}`);
      }, "RFQ saved"))}>
        <Field label="Title" error={e.title?.message}><input className="input" {...f.register("title")} /></Field>
        <Field label="Description" error={e.description?.message}><textarea className="input" rows={3} {...f.register("description")} /></Field>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label="Budget (INR)" error={e.budget?.message}><input className="input" type="number" step="0.01" {...f.register("budget", { valueAsNumber: true })} /></Field>
          <Field label="Submission deadline" error={e.deadline?.message}><input className="input" type="datetime-local" {...f.register("deadline")} /></Field>
        </div>
        <div className="space-y-2">
          <p className="text-sm font-medium">Items</p>
          {items.fields.map((field, i) => (
            <div key={field.id} className="flex flex-wrap gap-2">
              <input className="input min-w-40 flex-1" placeholder="Item name" aria-label="Item name" {...f.register(`items.${i}.itemName`)} />
              <input className="input w-24" type="number" aria-label="Quantity" {...f.register(`items.${i}.quantity`, { valueAsNumber: true })} />
              <input className="input w-24" aria-label="Unit" {...f.register(`items.${i}.unit`)} />
              <button type="button" className="btn-ghost" disabled={items.fields.length === 1} onClick={() => items.remove(i)}>Remove</button>
              {e.items?.[i] && <span className="w-full text-xs text-rose-600">Enter a name and a positive whole quantity</span>}
            </div>
          ))}
          <button type="button" className="btn-ghost" onClick={() => items.append({ itemName: "", quantity: 1, unit: "pcs" })}>Add item</button>
        </div>
        <button className="btn" disabled={busy}>Save draft</button>
      </form>
    </>
  );
}

export function RfqDetail() {
  const { id } = useParams();
  const { has } = useAuth();
  const { ask } = useUi();
  const { busy, run } = useAction();
  const nav = useNavigate();
  const { data: r, loading, error, reload } = useFetch<Rfq>(`/rfqs/${id}`);
  const manage = has("SUPER_ADMIN", "PROCUREMENT_MANAGER");
  const approved = useFetch<Page<{ id: number; companyName: string }>>(manage ? "/suppliers" : null, { status: "APPROVED", size: 100 });
  const [picked, setPicked] = useState<number[]>([]);

  const act = async (title: string, body: string, fn: () => Promise<unknown>) => {
    if ((await ask({ title, body })) !== null) run(async () => { await fn(); reload(); }, "Done");
  };
  if (!r) return <State loading={loading} error={error}>{null}</State>;
  const invitable = approved.data?.items.filter((s) => !r.invitations.some((i) => i.supplierId === s.id)) ?? [];
  const open = r.status === "DRAFT" || (r.status === "PUBLISHED" && !r.biddingClosed);

  return (
    <div className="space-y-4">
      <Header title={r.title} sub={r.description}>
        {manage && r.status === "DRAFT" && <>
          <Link className="btn-ghost" to={`/rfqs/${r.id}/edit`}>Edit</Link>
          <button className="btn-danger" disabled={busy} onClick={async () => {
            if ((await ask({ title: "Delete draft?", body: "This cannot be undone." })) !== null) run(async () => { await del(`/rfqs/${r.id}`); nav("/rfqs"); }, "Draft deleted");
          }}>Delete</button>
          <button className="btn" disabled={busy} onClick={() => act("Publish RFQ?", "Invited suppliers will be notified.", () => post(`/rfqs/${r.id}/publish`))}>Publish</button>
        </>}
        {manage && r.status === "PUBLISHED" && <button className="btn-ghost" onClick={() => act("Close RFQ?", "No more quotations will be accepted.", () => post(`/rfqs/${r.id}/close`))}>Close</button>}
        {!has("SUPPLIER") && r.biddingClosed && <Link className="btn" to={`/rfqs/${r.id}/compare`}>Compare quotations</Link>}
      </Header>
      <div className="card"><dl className="grid gap-4 sm:grid-cols-3">
        <Info label="Status"><Badge value={r.status} /></Info><Info label="Deadline">{dateTime(r.deadline)}</Info>
        {r.budget != null && <Info label="Budget">{money(r.budget)}</Info>}
      </dl></div>
      <Table rows={r.items} columns={[["Item", (i) => i.itemName], ["Quantity", (i) => `${i.quantity} ${i.unit}`]]} />

      {!has("SUPPLIER") && (
        <div className="card">
          <h2 className="mb-2 font-semibold">Invited suppliers</h2>
          {!r.invitations.length && <p className="text-sm text-slate-500">No suppliers invited yet.</p>}
          {r.invitations.map((i) => <p key={i.supplierId} className="py-1 text-sm">{i.companyName} <Badge value={i.submitted ? "SUBMITTED" : "PENDING"} /></p>)}
          {manage && open && invitable.length > 0 && (
            <div className="mt-3 border-t border-slate-100 pt-3">
              {invitable.map((s) => (
                <label key={s.id} className="mr-4 inline-flex items-center gap-2 text-sm">
                  <input type="checkbox" checked={picked.includes(s.id)} onChange={(e) => setPicked(e.target.checked ? [...picked, s.id] : picked.filter((x) => x !== s.id))} />{s.companyName}
                </label>
              ))}
              <div><button className="btn mt-2" disabled={!picked.length || busy} onClick={() => run(async () => { await post(`/rfqs/${r.id}/invite-suppliers`, { supplierIds: picked }); setPicked([]); reload(); }, "Suppliers invited")}>Invite selected</button></div>
            </div>
          )}
        </div>
      )}
      {has("SUPPLIER") && <MyQuote rfq={r} />}
    </div>
  );
}

function MyQuote({ rfq }: { rfq: Rfq }) {
  const mine = useFetch<Quote[]>("/quotations/mine");
  if (!mine.data) return <State loading={mine.loading} error={mine.error}>{null}</State>;
  return <QuoteForm rfq={rfq} existing={mine.data.find((q) => q.rfqId === rfq.id)} reload={mine.reload} />;
}

function QuoteForm({ rfq, existing, reload }: { rfq: Rfq; existing?: Quote; reload: () => void }) {
  const { busy, run } = useAction();
  const [terms, setTerms] = useState({ taxRate: existing?.taxRate ?? 18, deliveryDays: existing?.deliveryDays ?? 7, warrantyMonths: existing?.warrantyMonths ?? 12, notes: existing?.notes ?? "" });
  const [prices, setPrices] = useState<Record<number, string>>(Object.fromEntries(existing?.items.map((i) => [i.rfqItemId, String(i.unitPrice)]) ?? []));
  const open = rfq.status === "PUBLISHED" && !rfq.biddingClosed;
  const estimate = rfq.items.reduce((sum, i) => sum + i.quantity * Number(prices[i.id] || 0), 0) * (1 + terms.taxRate / 100);
  return (
    <form className="card space-y-3" onSubmit={(e) => {
      e.preventDefault();
      const body = { rfqId: rfq.id, ...terms, items: rfq.items.map((i) => ({ rfqItemId: i.id, unitPrice: Number(prices[i.id]) })) };
      run(async () => { await (existing ? put(`/quotations/${existing.id}`, body) : post("/quotations", body)); reload(); }, "Quotation saved");
    }}>
      <h2 className="font-semibold">Your quotation {existing && <><Badge value={existing.status} /> <span className="text-xs text-slate-500">revision {existing.revision}</span></>}</h2>
      {rfq.items.map((i) => (
        <Field key={i.id} label={`${i.itemName} (${i.quantity} ${i.unit}), unit price`}>
          <input className="input" type="number" min="0.01" step="0.01" required disabled={!open} value={prices[i.id] ?? ""} onChange={(e) => setPrices({ ...prices, [i.id]: e.target.value })} />
        </Field>
      ))}
      <div className="grid gap-3 sm:grid-cols-3">
        {([["taxRate", "GST %"], ["deliveryDays", "Delivery days"], ["warrantyMonths", "Warranty months"]] as const).map(([k, l]) => (
          <Field key={k} label={l}><input className="input" type="number" min="0" disabled={!open} value={terms[k]} onChange={(e) => setTerms({ ...terms, [k]: Number(e.target.value) })} /></Field>
        ))}
      </div>
      <Field label="Notes"><textarea className="input" maxLength={1000} disabled={!open} value={terms.notes} onChange={(e) => setTerms({ ...terms, notes: e.target.value })} /></Field>
      <p className="text-sm">Estimated total: <b>{money(estimate)}</b></p>
      {open ? <button className="btn" disabled={busy}>{existing ? "Update quotation" : "Submit quotation"}</button> : <p className="text-sm text-slate-500">Submissions are closed.</p>}
    </form>
  );
}

export function Compare() {
  const { id } = useParams();
  const { has } = useAuth();
  const { ask } = useUi();
  const { run } = useAction();
  const nav = useNavigate();
  const { data, loading, error, reload } = useFetch<Comparison[]>(`/rfqs/${id}/compare`);
  const manage = has("SUPER_ADMIN", "PROCUREMENT_MANAGER");
  const select = async (c: Comparison) => {
    if ((await ask({ title: "Award this quotation?", body: `${c.quotation.supplierName}, ${money(c.quotation.totalAmount)}` })) !== null)
      run(async () => { await post(`/quotations/${c.quotation.id}/select`); reload(); }, "Quotation selected");
  };
  return (
    <>
      <Header title="Quotation comparison" sub="Score = price 40%, delivery 20%, quality 20%, rating 10%, warranty 10%" />
      <State loading={loading && !data} error={error} empty={data && !data.length}>
        {data && <Table rows={data} columns={[
          ["Rank", (c) => data.indexOf(c) + 1],
          ["Supplier", (c) => c.quotation.supplierName],
          ["Total", (c) => <>{money(c.quotation.totalAmount)}{!c.withinBudget && <span className="block text-xs text-rose-600">Over budget</span>}</>],
          ["Delivery", (c) => `${c.quotation.deliveryDays} days`], ["Warranty", (c) => `${c.quotation.warrantyMonths} mo`],
          ["Rating / quality", (c) => `${c.supplierRating} / ${c.qualityScore}`],
          ["Score", (c) => <span title={`price ${c.score.priceScore}, delivery ${c.score.deliveryScore}, quality ${c.score.qualityScore}, rating ${c.score.ratingScore}, warranty ${c.score.warrantyScore}`} className="text-base font-semibold">{c.score.score}</span>],
          ["Action", (c) => c.quotation.status === "SELECTED"
            ? (manage ? <button className="btn" onClick={() => run(async () => { const po = await post<{ id: number }>("/purchase-orders", { quotationId: c.quotation.id }); nav(`/orders/${po.id}`); }, "Draft PO created")}>Create PO</button> : <Badge value="SELECTED" />)
            : manage && c.quotation.status === "SUBMITTED" ? <button className="btn-ghost" onClick={() => select(c)}>Select</button> : <Badge value={c.quotation.status} />],
        ]} />}
      </State>
    </>
  );
}
