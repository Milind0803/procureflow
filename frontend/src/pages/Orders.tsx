import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { date, dateTime, download, money, post } from "../api";
import { useAuth } from "../auth";
import { Badge, Header, Info, PagedTable, State, Table, useAction, useFetch, useUi } from "../ui";

type Item = { id: number; itemName: string; quantity: number; unitPrice: number; deliveredQuantity: number };
type Po = { id: number; poNumber: string; supplierName: string; status: string; taxRate: number; subtotal: number; totalAmount: number; expectedDeliveryDate: string | null; rated: boolean; createdAt: string; items: Item[] };
type Entry = { action: string; details: string | null; at: string };
const STATUSES = ["DRAFT", "PENDING_APPROVAL", "APPROVED", "REJECTED", "SENT_TO_SUPPLIER", "PARTIALLY_DELIVERED", "COMPLETED", "CANCELLED"];

export function Orders() {
  return (
    <>
      <Header title="Purchase orders" sub="Create orders from a selected quotation on the comparison screen" />
      <PagedTable<Po> url="/purchase-orders" statuses={STATUSES} sorts={[["totalAmount,desc", "Highest value"]]}
        columns={[
          ["PO number", (p) => <Link className="font-medium text-brand-600" to={`/orders/${p.id}`}>{p.poNumber}</Link>],
          ["Supplier", (p) => p.supplierName], ["Total", (p) => money(p.totalAmount)],
          ["Status", (p) => <Badge value={p.status} />], ["Created", (p) => date(p.createdAt)],
        ]} />
    </>
  );
}

export function OrderDetail() {
  const { id } = useParams();
  const { has } = useAuth();
  const { ask } = useUi();
  const { busy, run } = useAction();
  const { data: po, loading, error, reload } = useFetch<Po>(`/purchase-orders/${id}`);
  const history = useFetch<Entry[]>(`/purchase-orders/${id}/history`);
  const [delivery, setDelivery] = useState<Record<number, number>>({});
  const [rating, setRating] = useState({ rating: 4, qualityScore: 80 });
  if (!po) return <State loading={loading} error={error}>{null}</State>;

  const manage = has("SUPER_ADMIN", "PROCUREMENT_MANAGER");
  const approver = has("SUPER_ADMIN", "PROCUREMENT_MANAGER", "FINANCE_MANAGER");
  const receiving = manage && ["SENT_TO_SUPPLIER", "PARTIALLY_DELIVERED"].includes(po.status);
  const refresh = () => { reload(); history.reload(); };
  const act = async (path: string, title: string, input?: string) => {
    const comment = await ask({ title, body: `${po.poNumber}, ${money(po.totalAmount)}`, input });
    if (comment !== null) run(async () => { await post(`/purchase-orders/${po.id}/${path}`, { comment }); refresh(); }, "Done");
  };

  return (
    <div className="space-y-4">
      <Header title={po.poNumber} sub={po.supplierName}>
        <button className="btn-ghost" onClick={() => run(() => download(`/purchase-orders/${po.id}/pdf`, `${po.poNumber}.pdf`))}>Download PDF</button>
        {manage && po.status === "DRAFT" && <button className="btn" disabled={busy} onClick={() => act("submit", "Submit for approval?")}>Submit for approval</button>}
        {approver && po.status === "PENDING_APPROVAL" && <>
          <button className="btn" disabled={busy} onClick={() => act("approve", "Approve this order?", "Comment (optional)")}>Approve</button>
          <button className="btn-danger" disabled={busy} onClick={() => act("reject", "Reject this order?", "Reason (required)")}>Reject</button>
        </>}
        {manage && po.status === "APPROVED" && <button className="btn" disabled={busy} onClick={() => act("send", "Send to supplier?")}>Send to supplier</button>}
        {manage && ["DRAFT", "PENDING_APPROVAL", "APPROVED", "SENT_TO_SUPPLIER"].includes(po.status) && <button className="btn-ghost" onClick={() => act("cancel", "Cancel this order?", "Reason")}>Cancel order</button>}
      </Header>
      <div className="card"><dl className="grid gap-4 sm:grid-cols-4">
        <Info label="Status"><Badge value={po.status} /></Info><Info label="Subtotal">{money(po.subtotal)}</Info>
        <Info label={`Total (tax ${po.taxRate}%)`}>{money(po.totalAmount)}</Info><Info label="Expected delivery">{date(po.expectedDeliveryDate)}</Info>
      </dl></div>
      <Table rows={po.items} columns={[
        ["Item", (i) => i.itemName], ["Ordered", (i) => i.quantity], ["Unit price", (i) => money(i.unitPrice)], ["Delivered", (i) => i.deliveredQuantity],
        ...(receiving ? [["Receive now", (i: Item) => <input className="input w-24" type="number" min={0} max={i.quantity - i.deliveredQuantity} aria-label={`Receive ${i.itemName}`}
          value={delivery[i.id] ?? ""} onChange={(e) => setDelivery({ ...delivery, [i.id]: Number(e.target.value) })} />] as [string, (i: Item) => React.ReactNode]] : []),
      ]} />
      {receiving && <button className="btn" disabled={busy || !Object.values(delivery).some((q) => q > 0)} onClick={() => run(async () => {
        const items = Object.entries(delivery).filter(([, q]) => q > 0).map(([itemId, quantity]) => ({ itemId: Number(itemId), quantity }));
        await post(`/purchase-orders/${po.id}/deliveries`, { items });
        setDelivery({});
        refresh();
      }, "Delivery recorded")}>Record delivery</button>}
      {manage && po.status === "COMPLETED" && !po.rated && (
        <div className="card flex flex-wrap items-end gap-3">
          <label className="text-sm">Rating (1-5)<input className="input w-24" type="number" min={1} max={5} value={rating.rating} onChange={(e) => setRating({ ...rating, rating: Number(e.target.value) })} /></label>
          <label className="text-sm">Quality (0-100)<input className="input w-28" type="number" min={0} max={100} value={rating.qualityScore} onChange={(e) => setRating({ ...rating, qualityScore: Number(e.target.value) })} /></label>
          <button className="btn" onClick={() => run(async () => { await post(`/purchase-orders/${po.id}/rating`, rating); refresh(); }, "Supplier rated")}>Rate supplier</button>
        </div>
      )}
      {!!history.data?.length && (
        <div className="card"><h2 className="mb-2 font-semibold">History</h2>
          {history.data.map((h, i) => <p key={i} className="border-l-2 border-brand-100 py-1 pl-3 text-sm"><b>{h.action.replaceAll("_", " ")}</b> {h.details} <span className="text-slate-400">{dateTime(h.at)}</span></p>)}
        </div>
      )}
    </div>
  );
}
