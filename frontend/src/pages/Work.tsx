import { zodResolver } from "@hookform/resolvers/zod";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { Link, useNavigate } from "react-router-dom";
import { z } from "zod";
import { date, money, post } from "../api";
import { useAuth } from "../auth";
import { Badge, Field, Header, PagedTable, State, Table, useAction, useFetch, useUi } from "../ui";

type Approval = { id: number; entityType: "PURCHASE_REQUEST" | "PURCHASE_ORDER"; entityId: number; stepOrder: number; requiredRole: string; amount: number; createdAt: string };
type Request = { id: number; title: string; itemName: string; quantity: number; estimatedAmount: number; status: string; createdAt: string };

export function Approvals() {
  const { ask } = useUi();
  const { run } = useAction();
  const { data, loading, error, reload } = useFetch<Approval[]>("/approvals/pending");
  const decide = async (a: Approval, path: "approve" | "reject") => {
    const comment = await ask({ title: `${path === "approve" ? "Approve" : "Reject"}?`, body: `${a.entityType.replaceAll("_", " ")} #${a.entityId}, ${money(a.amount)}`, input: path === "approve" ? "Comment (optional)" : "Reason (required)" });
    if (comment !== null) run(async () => { await post(`/approvals/${a.id}/${path}`, { comment }); reload(); }, "Recorded");
  };
  return (
    <>
      <Header title="Pending approvals" sub="You cannot approve your own request or two levels of the same one" />
      <State loading={loading && !data} error={error} empty={data && !data.length}>
        {data && <Table rows={data} columns={[
          ["Document", (a) => a.entityType === "PURCHASE_ORDER" ? <Link className="text-brand-600" to={`/orders/${a.entityId}`}>Purchase order #{a.entityId}</Link> : <Link className="text-brand-600" to="/requests">Purchase request #{a.entityId}</Link>],
          ["Level", (a) => `${a.stepOrder}: ${a.requiredRole.replaceAll("_", " ")}`], ["Amount", (a) => money(a.amount)], ["Raised", (a) => date(a.createdAt)],
          ["Action", (a) => <div className="flex gap-2"><button className="btn" onClick={() => decide(a, "approve")}>Approve</button><button className="btn-ghost" onClick={() => decide(a, "reject")}>Reject</button></div>],
        ]} />}
      </State>
    </>
  );
}

const schema = z.object({
  title: z.string().min(1, "Required").max(160), justification: z.string().min(1, "Required").max(1000),
  itemName: z.string().min(1, "Required"), quantity: z.number({ error: "Number" }).int().positive(),
  estimatedAmount: z.number({ error: "Number" }).positive(),
});

export function Requests() {
  const { has } = useAuth();
  const { busy, run } = useAction();
  const nav = useNavigate();
  const [open, setOpen] = useState(false);
  const [version, setVersion] = useState(0);
  const f = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema) });
  const e = f.formState.errors;
  return (
    <>
      <Header title="Purchase requests"><button className="btn" onClick={() => setOpen(!open)}>{open ? "Close" : "New request"}</button></Header>
      {open && (
        <form className="card mb-4 grid gap-3 sm:grid-cols-2" onSubmit={f.handleSubmit((v) => run(async () => { await post("/purchase-requests", v); f.reset(); setOpen(false); setVersion(version + 1); }, "Sent for approval"))}>
          <Field label="Title" error={e.title?.message}><input className="input" {...f.register("title")} /></Field>
          <Field label="Item" error={e.itemName?.message}><input className="input" {...f.register("itemName")} /></Field>
          <Field label="Quantity" error={e.quantity?.message}><input className="input" type="number" {...f.register("quantity", { valueAsNumber: true })} /></Field>
          <Field label="Estimated amount (INR)" error={e.estimatedAmount?.message}><input className="input" type="number" step="0.01" {...f.register("estimatedAmount", { valueAsNumber: true })} /></Field>
          <Field label="Why is it needed?" error={e.justification?.message}><textarea className="input" {...f.register("justification")} /></Field>
          <div className="self-end"><button className="btn" disabled={busy}>Submit</button></div>
        </form>
      )}
      <PagedTable<Request> url="/purchase-requests" version={version} columns={[
        ["Title", (r) => r.title], ["Item", (r) => `${r.quantity} × ${r.itemName}`], ["Estimate", (r) => money(r.estimatedAmount)],
        ["Status", (r) => <Badge value={r.status} />], ["Raised", (r) => date(r.createdAt)],
        ["Action", (r) => r.status === "APPROVED" && has("SUPER_ADMIN", "PROCUREMENT_MANAGER")
          ? <button className="btn-ghost" onClick={() => run(async () => { const id = await post<number>(`/purchase-requests/${r.id}/convert`); nav(`/rfqs/${id}`); }, "Draft RFQ created")}>Create RFQ</button> : null],
      ]} />
    </>
  );
}
