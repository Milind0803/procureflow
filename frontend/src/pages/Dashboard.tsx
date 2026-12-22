import { useState } from "react";
import { Link } from "react-router-dom";
import { Bar, BarChart, CartesianGrid, Cell, Legend, Line, LineChart, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { money, type Role } from "../api";
import { useAuth } from "../auth";
import { Header, State, Table, useFetch } from "../ui";

type Overview = Record<string, number> & { purchase_orders_by_status: { status: string; count: number; amount: number }[] };
type Spend = { month: string; committed: number; invoiced: number };
type Perf = { supplier_id: number; company_name: string; rating: number; quality_score: number; orders: number; completed: number; on_time_pct: number | null; spend: number };

const COLORS = ["#0f766e", "#0ea5e9", "#f59e0b", "#e11d48", "#8b5cf6", "#64748b", "#22c55e", "#f97316"];

const CARDS: Partial<Record<Role, [string, string, boolean?][]>> = {
  SUPER_ADMIN: [["total_suppliers", "Total suppliers"], ["total_purchase_orders", "Purchase orders"], ["total_spend", "Procurement spend", true], ["pending_approvals", "Pending approvals"], ["total_invoices", "Invoices"]],
  PROCUREMENT_MANAGER: [["active_rfqs", "Active RFQs"], ["supplier_participation_pct", "Supplier participation %"], ["pending_quotations", "Pending quotations"], ["total_purchase_orders", "Purchase orders"]],
  FINANCE_MANAGER: [["pending_invoices", "Pending invoices"], ["approved_invoices", "Approved invoices"], ["rejected_invoices", "Rejected invoices"], ["invoice_discrepancies", "Discrepancies"], ["total_spend", "Committed spend", true]],
};

function SpendingChart() {
  const [months, setMonths] = useState(6);
  const { data, loading, error } = useFetch<Spend[]>("/analytics/spending", { months });
  return (
    <div className="card">
      <div className="mb-3 flex items-center justify-between">
        <h2 className="font-semibold">Monthly spending</h2>
        <select className="input w-32" aria-label="Period" value={months} onChange={(e) => setMonths(Number(e.target.value))}>
          {[3, 6, 12, 24].map((m) => <option key={m} value={m}>{m} months</option>)}
        </select>
      </div>
      <State loading={loading && !data} error={error}>
        <ResponsiveContainer width="100%" height={260}>
          <LineChart data={data}>
            <CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="month" fontSize={12} /><YAxis fontSize={12} width={80} />
            <Tooltip formatter={(v) => money(Number(v))} /><Legend />
            <Line dataKey="committed" name="PO committed" stroke="#0f766e" strokeWidth={2} />
            <Line dataKey="invoiced" name="Invoices approved" stroke="#0ea5e9" strokeWidth={2} />
          </LineChart>
        </ResponsiveContainer>
      </State>
    </div>
  );
}

function StatusChart({ data }: { data: Overview["purchase_orders_by_status"] }) {
  return (
    <div className="card">
      <h2 className="mb-3 font-semibold">Purchase order status</h2>
      <State empty={!data.length}>
        <ResponsiveContainer width="100%" height={260}>
          <PieChart>
            <Pie data={data} dataKey="count" nameKey="status" innerRadius={50} outerRadius={90}>
              {data.map((d, i) => <Cell key={d.status} fill={COLORS[i % COLORS.length]} />)}
            </Pie>
            <Tooltip /><Legend />
          </PieChart>
        </ResponsiveContainer>
      </State>
    </div>
  );
}

function Performance() {
  const { data, loading, error } = useFetch<Perf[]>("/analytics/suppliers");
  return (
    <State loading={loading} error={error} empty={!data?.length}>
      {data && (
        <div className="space-y-4">
          <div className="card">
            <h2 className="mb-3 font-semibold">Spend by supplier</h2>
            <ResponsiveContainer width="100%" height={240}>
              <BarChart data={data.slice(0, 8)}>
                <XAxis dataKey="company_name" fontSize={11} /><YAxis fontSize={12} width={80} />
                <Tooltip formatter={(v) => money(Number(v))} /><Bar dataKey="spend" fill="#0f766e" />
              </BarChart>
            </ResponsiveContainer>
          </div>
          <Table rows={data} columns={[
            ["Supplier", (p) => <Link className="text-brand-600" to={`/suppliers/${p.supplier_id}`}>{p.company_name}</Link>],
            ["Orders", (p) => p.orders], ["Completed", (p) => p.completed],
            ["On time", (p) => (p.on_time_pct == null ? "No data" : `${p.on_time_pct}%`)],
            ["Rating", (p) => p.rating], ["Quality", (p) => p.quality_score], ["Spend", (p) => money(p.spend)],
          ]} />
        </div>
      )}
    </State>
  );
}

export function Dashboard() {
  const { user, has } = useAuth();
  const staff = has("SUPER_ADMIN", "PROCUREMENT_MANAGER", "FINANCE_MANAGER");
  const { data, loading, error } = useFetch<Overview>(staff ? "/analytics/overview" : null);
  if (!staff) {
    const links = has("SUPPLIER")
      ? [["/suppliers", "Company profile"], ["/rfqs", "RFQ invitations"], ["/orders", "My purchase orders"], ["/invoices", "My invoices"]]
      : [["/requests", "Raise and track purchase requests"]];
    return (
      <>
        <Header title={`Welcome, ${user?.fullName}`} />
        <div className="grid gap-3 sm:grid-cols-2">{links.map(([to, label]) => <Link key={to} to={to} className="card font-medium hover:border-brand-600">{label} →</Link>)}</div>
      </>
    );
  }
  const role = (["SUPER_ADMIN", "FINANCE_MANAGER", "PROCUREMENT_MANAGER"] as Role[]).find((r) => has(r))!;
  return (
    <>
      <Header title="Dashboard" sub={role.replaceAll("_", " ").toLowerCase()} />
      <State loading={loading} error={error}>
        {data && (
          <div className="space-y-4">
            <div className="grid grid-cols-2 gap-3 lg:grid-cols-5">
              {CARDS[role]!.map(([key, label, isMoney]) => (
                <div key={key} className="card"><p className="text-xs text-slate-500">{label}</p><p className="mt-1 text-xl font-semibold">{isMoney ? money(data[key]) : data[key]}</p></div>
              ))}
            </div>
            <div className="grid gap-4 lg:grid-cols-2"><SpendingChart /><StatusChart data={data.purchase_orders_by_status} /></div>
            {role === "PROCUREMENT_MANAGER" && <Performance />}
          </div>
        )}
      </State>
    </>
  );
}

export function Analytics() {
  return (
    <>
      <Header title="Analytics" sub="Spending and supplier performance" />
      <div className="space-y-4"><SpendingChart /><Performance /></div>
    </>
  );
}
