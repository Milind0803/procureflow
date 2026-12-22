import { zodResolver } from "@hookform/resolvers/zod";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { Link, useParams } from "react-router-dom";
import { z } from "zod";
import { date, download, http, patch, post, put } from "../api";
import { useAuth } from "../auth";
import { Badge, Field, Header, Info, PagedTable, State, useAction, useFetch, useUi } from "../ui";

type Supplier = {
  id: number; companyName: string; contactPerson: string; email: string; phone: string; address: string; gstNumber: string;
  panNumber: string; category: string; status: string; statusReason?: string; rating: number; qualityScore: number; ratingCount: number; createdAt: string;
};
type Doc = { id: number; docType: string; fileName: string; uploadedAt: string };

const req = z.string().min(1, "Required");
const schema = z.object({
  companyName: req, contactPerson: req, email: z.email("Invalid email"), phone: z.string().regex(/^\+?[0-9 -]{8,20}$/, "Invalid phone"),
  address: req, category: req,
  gstNumber: z.string().regex(/^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/, "Invalid GSTIN"),
  panNumber: z.string().regex(/^[A-Z]{5}[0-9]{4}[A-Z]$/, "Invalid PAN"),
});
type Form = z.infer<typeof schema>;
const LABELS: [keyof Form, string][] = [["companyName", "Company name"], ["contactPerson", "Contact person"], ["email", "Email"], ["phone", "Phone"], ["address", "Address"], ["category", "Category"], ["gstNumber", "GST number"], ["panNumber", "PAN number"]];

function SupplierForm({ initial, onSaved }: { initial?: Supplier; onSaved: () => void }) {
  const { busy, run } = useAction();
  const f = useForm<Form>({ resolver: zodResolver(schema), defaultValues: initial });
  return (
    <form className="card grid gap-3 sm:grid-cols-2" onSubmit={f.handleSubmit((v) => run(async () => {
      await (initial ? put(`/suppliers/${initial.id}`, v) : post("/suppliers", v));
      onSaved();
    }, "Supplier saved"))}>
      {LABELS.map(([name, label]) => (
        <Field key={name} label={label} error={f.formState.errors[name]?.message}><input className="input" {...f.register(name)} /></Field>
      ))}
      <div className="sm:col-span-2"><button className="btn" disabled={busy}>Save</button></div>
    </form>
  );
}

export function Suppliers() {
  const { has } = useAuth();
  const [adding, setAdding] = useState(false);
  const [version, setVersion] = useState(0);
  if (has("SUPPLIER")) return <MyProfile />;
  return (
    <>
      <Header title="Suppliers">
        {has("SUPER_ADMIN", "PROCUREMENT_MANAGER") && <button className="btn" onClick={() => setAdding(!adding)}>{adding ? "Close" : "Add supplier"}</button>}
      </Header>
      {adding && <div className="mb-4"><SupplierForm onSaved={() => { setAdding(false); setVersion(version + 1); }} /></div>}
      <PagedTable<Supplier> url="/suppliers" version={version} search="Search name or GSTIN" statuses={["PENDING", "APPROVED", "REJECTED", "SUSPENDED"]}
        sorts={[["companyName,asc", "Name A-Z"], ["rating,desc", "Highest rating"]]}
        columns={[
          ["Company", (s) => <Link className="font-medium text-brand-600" to={`/suppliers/${s.id}`}>{s.companyName}</Link>],
          ["Category", (s) => s.category], ["GSTIN", (s) => s.gstNumber], ["Rating", (s) => (s.ratingCount ? s.rating : "-")],
          ["Status", (s) => <Badge value={s.status} />], ["Created", (s) => date(s.createdAt)],
        ]} />
    </>
  );
}

function MyProfile() {
  const { data, loading, error, reload } = useFetch<Supplier>("/suppliers/me");
  const missing = error.includes("not found");
  return (
    <>
      <Header title="Company profile" sub={missing ? "Complete your registration to receive RFQs" : undefined} />
      {missing ? <SupplierForm onSaved={reload} /> : <State loading={loading} error={error}>{data && <Profile supplier={data} reload={reload} />}</State>}
    </>
  );
}

export function SupplierDetail() {
  const { id } = useParams();
  const { data, loading, error, reload } = useFetch<Supplier>(`/suppliers/${id}`);
  return <State loading={loading && !data} error={error}>{data && <><Header title={data.companyName} /><Profile supplier={data} reload={reload} /></>}</State>;
}

function Profile({ supplier: s, reload }: { supplier: Supplier; reload: () => void }) {
  const { has } = useAuth();
  const { ask } = useUi();
  const { busy, run } = useAction();
  const [editing, setEditing] = useState(false);
  const docs = useFetch<Doc[]>(`/suppliers/${s.id}/documents`);
  const [docType, setDocType] = useState("GST_CERTIFICATE");
  const canEdit = has("SUPER_ADMIN", "PROCUREMENT_MANAGER", "SUPPLIER");

  const setStatus = async (status: string) => {
    const reason = await ask({ title: `Set status to ${status}?`, body: s.companyName, input: status === "APPROVED" ? "Note (optional)" : "Reason (required)" });
    if (reason !== null) run(async () => { await patch(`/suppliers/${s.id}/status`, { status, reason }); reload(); }, "Status updated");
  };
  const upload = (file?: File) => {
    if (!file) return;
    const body = new FormData();
    body.append("file", file);
    body.append("docType", docType);
    run(async () => { await http.post(`/suppliers/${s.id}/documents`, body); docs.reload(); }, "Document uploaded");
  };

  return (
    <div className="space-y-4">
      <div className="card">
        <dl className="grid gap-4 sm:grid-cols-3">
          <Info label="Status"><Badge value={s.status} /> {s.statusReason}</Info>
          <Info label="Contact">{s.contactPerson}</Info><Info label="Email">{s.email}</Info><Info label="Phone">{s.phone}</Info>
          <Info label="GSTIN">{s.gstNumber}</Info><Info label="PAN">{s.panNumber}</Info><Info label="Category">{s.category}</Info>
          <Info label="Rating">{s.ratingCount ? `${s.rating} / 5 (${s.ratingCount} orders)` : "Not rated"}</Info>
          <Info label="Quality score">{s.ratingCount ? s.qualityScore : "-"}</Info><Info label="Address">{s.address}</Info>
        </dl>
        <div className="mt-4 flex flex-wrap gap-2">
          {canEdit && <button className="btn-ghost" onClick={() => setEditing(!editing)}>{editing ? "Close editor" : "Edit"}</button>}
          {has("SUPER_ADMIN", "PROCUREMENT_MANAGER") && ["APPROVED", "REJECTED", "SUSPENDED"].filter((x) => x !== s.status).map((x) => (
            <button key={x} className={x === "APPROVED" ? "btn" : "btn-ghost"} disabled={busy} onClick={() => setStatus(x)}>{x === "APPROVED" ? "Approve" : x === "REJECTED" ? "Reject" : "Suspend"}</button>
          ))}
        </div>
      </div>
      {editing && <SupplierForm initial={s} onSaved={() => { setEditing(false); reload(); }} />}
      <div className="card">
        <h2 className="mb-2 font-semibold">Documents</h2>
        {!docs.data?.length && <p className="text-sm text-slate-500">No documents uploaded.</p>}
        <ul className="divide-y divide-slate-100 text-sm">
          {docs.data?.map((d) => (
            <li key={d.id} className="flex justify-between py-2"><span>{d.docType.replaceAll("_", " ")}: {d.fileName}</span>
              <button className="text-brand-600" onClick={() => run(() => download(`/suppliers/${s.id}/documents/${d.id}`, d.fileName))}>Download</button></li>
          ))}
        </ul>
        {canEdit && (
          <div className="mt-3 flex flex-wrap gap-2">
            <select className="input w-56" aria-label="Document type" value={docType} onChange={(e) => setDocType(e.target.value)}>
              {["GST_CERTIFICATE", "PAN_CARD", "REGISTRATION", "OTHER"].map((t) => <option key={t}>{t}</option>)}
            </select>
            <input type="file" accept=".pdf,.png,.jpg,.jpeg" disabled={busy} onChange={(e) => upload(e.target.files?.[0])} className="text-sm" />
          </div>
        )}
      </div>
    </div>
  );
}
