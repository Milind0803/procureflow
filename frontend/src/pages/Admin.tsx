import { useState } from "react";
import { date, post, put, type Role, type User } from "../api";
import { useAuth } from "../auth";
import { Badge, Field, Header, PagedTable, Table, useAction, useFetch, useUi } from "../ui";

const ROLES: Role[] = ["SUPER_ADMIN", "PROCUREMENT_MANAGER", "FINANCE_MANAGER", "EMPLOYEE", "SUPPLIER"];

export function Users() {
  const { busy, run } = useAction();
  const [version, setVersion] = useState(0);
  const [form, setForm] = useState({ fullName: "", email: "", password: "", role: "PROCUREMENT_MANAGER" as Role });
  const { ask } = useUi();
  const update = async (u: User, status: string, roles: Role[]) => {
    if ((await ask({ title: "Change account?", body: `${u.email}: ${status}, ${roles.join(", ")}` })) !== null)
      run(async () => { await put(`/users/${u.id}`, { status, roles }); setVersion((v) => v + 1); }, "Account updated");
  };
  return (
    <>
      <Header title="User management" />
      <form className="card mb-4 grid gap-3 sm:grid-cols-5" onSubmit={(e) => { e.preventDefault(); run(async () => { await post("/users", { ...form, roles: [form.role] }); setForm({ ...form, fullName: "", email: "", password: "" }); setVersion((v) => v + 1); }, "User created"); }}>
        <Field label="Name"><input className="input" required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} /></Field>
        <Field label="Email"><input className="input" type="email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></Field>
        <Field label="Password"><input className="input" type="password" required minLength={10} autoComplete="new-password" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} /></Field>
        <Field label="Role"><select className="input" value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value as Role })}>{ROLES.map((r) => <option key={r}>{r}</option>)}</select></Field>
        <div className="self-end"><button className="btn" disabled={busy}>Add user</button></div>
      </form>
      <PagedTable<User> url="/users" version={version} search="Search name or email" columns={[
        ["Name", (u) => <>{u.fullName}<span className="block text-xs text-slate-500">{u.email}</span></>],
        ["Role", (u) => <select className="input w-56" aria-label="Role" value={u.roles[0]} onChange={(e) => update(u, u.status, [e.target.value as Role])}>{ROLES.map((r) => <option key={r}>{r}</option>)}</select>],
        ["Status", (u) => <Badge value={u.status} />], ["Joined", (u) => date(u.createdAt)],
        ["Action", (u) => <button className="btn-ghost" onClick={() => update(u, u.status === "ACTIVE" ? "SUSPENDED" : "ACTIVE", u.roles)}>{u.status === "ACTIVE" ? "Suspend" : "Activate"}</button>],
      ]} />
    </>
  );
}

type Workflow = { id: number; name: string; entityType: string; minAmount: number; steps: Role[] };

function Workflows() {
  const { busy, run } = useAction();
  const { data, reload } = useFetch<Workflow[]>("/approval-workflows");
  const [w, setW] = useState({ name: "", entityType: "PURCHASE_ORDER", minAmount: 0, steps: "PROCUREMENT_MANAGER,FINANCE_MANAGER" });
  return (
    <div className="card space-y-3">
      <h2 className="font-semibold">Approval workflows</h2>
      {data && <Table rows={data} columns={[["Name", (x) => x.name], ["Applies to", (x) => x.entityType.replaceAll("_", " ")], ["From amount", (x) => x.minAmount], ["Levels", (x) => x.steps.join(" → ")]]} />}
      <form className="grid gap-3 sm:grid-cols-5" onSubmit={(e) => { e.preventDefault(); run(async () => { await post("/approval-workflows", { ...w, steps: w.steps.split(",") }); reload(); }, "Workflow saved"); }}>
        <Field label="Name"><input className="input" required value={w.name} onChange={(e) => setW({ ...w, name: e.target.value })} /></Field>
        <Field label="Applies to"><select className="input" value={w.entityType} onChange={(e) => setW({ ...w, entityType: e.target.value })}><option>PURCHASE_ORDER</option><option>PURCHASE_REQUEST</option></select></Field>
        <Field label="From amount"><input className="input" type="number" min={0} value={w.minAmount} onChange={(e) => setW({ ...w, minAmount: Number(e.target.value) })} /></Field>
        <Field label="Levels"><select className="input" value={w.steps} onChange={(e) => setW({ ...w, steps: e.target.value })}>
          <option value="PROCUREMENT_MANAGER">Procurement only</option><option value="PROCUREMENT_MANAGER,FINANCE_MANAGER">Procurement → Finance</option><option value="PROCUREMENT_MANAGER,FINANCE_MANAGER,SUPER_ADMIN">Procurement → Finance → Admin</option>
        </select></Field>
        <div className="self-end"><button className="btn" disabled={busy}>Save</button></div>
      </form>
    </div>
  );
}

export function SettingsPage() {
  const { user, has, setUser, logout } = useAuth();
  const { busy, run } = useAction();
  const [name, setName] = useState(user!.fullName);
  const [pw, setPw] = useState({ currentPassword: "", newPassword: "" });
  return (
    <div className="space-y-4">
      <Header title="Profile and settings" sub={user!.email} />
      <form className="card flex flex-wrap items-end gap-3" onSubmit={(e) => { e.preventDefault(); run(async () => setUser(await put<User>("/users/me", { fullName: name })), "Profile saved"); }}>
        <Field label="Full name"><input className="input" required value={name} onChange={(e) => setName(e.target.value)} /></Field>
        <button className="btn" disabled={busy}>Save</button>
      </form>
      <form className="card flex flex-wrap items-end gap-3" onSubmit={(e) => { e.preventDefault(); run(async () => { await post("/users/me/password", pw); await logout(); }, "Password changed. Sign in again."); }}>
        <Field label="Current password"><input className="input" type="password" required autoComplete="current-password" value={pw.currentPassword} onChange={(e) => setPw({ ...pw, currentPassword: e.target.value })} /></Field>
        <Field label="New password"><input className="input" type="password" required minLength={10} autoComplete="new-password" value={pw.newPassword} onChange={(e) => setPw({ ...pw, newPassword: e.target.value })} /></Field>
        <button className="btn" disabled={busy}>Change password</button>
      </form>
      {has("SUPER_ADMIN") && <Workflows />}
    </div>
  );
}
