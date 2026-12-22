import { Bell, BarChart3, Bot, Building2, CheckSquare, ClipboardList, FileText, LayoutDashboard, LogOut, Menu, Receipt, Settings, ShoppingCart, Users } from "lucide-react";
import { useState } from "react";
import { Link, NavLink, Outlet } from "react-router-dom";
import { dateTime, post, type Role } from "./api";
import { useAuth } from "./auth";
import { useFetch } from "./ui";

const STAFF: Role[] = ["SUPER_ADMIN", "PROCUREMENT_MANAGER", "FINANCE_MANAGER"];
const NAV: { to: string; label: string; icon: typeof Bell; roles?: Role[] }[] = [
  { to: "/", label: "Dashboard", icon: LayoutDashboard },
  { to: "/requests", label: "Purchase Requests", icon: ClipboardList, roles: [...STAFF, "EMPLOYEE"] },
  { to: "/suppliers", label: "Suppliers", icon: Building2, roles: [...STAFF, "SUPPLIER"] },
  { to: "/rfqs", label: "RFQs", icon: FileText, roles: [...STAFF, "SUPPLIER"] },
  { to: "/orders", label: "Purchase Orders", icon: ShoppingCart, roles: [...STAFF, "SUPPLIER"] },
  { to: "/invoices", label: "Invoices", icon: Receipt, roles: [...STAFF, "SUPPLIER"] },
  { to: "/approvals", label: "Pending Approvals", icon: CheckSquare, roles: STAFF },
  { to: "/assistant", label: "AI Assistant", icon: Bot, roles: STAFF },
  { to: "/analytics", label: "Analytics", icon: BarChart3, roles: STAFF },
  { to: "/users", label: "User Management", icon: Users, roles: ["SUPER_ADMIN"] },
  { to: "/settings", label: "Profile & Settings", icon: Settings },
];

type Note = { id: number; title: string; message: string; read: boolean; createdAt: string };

export default function Layout() {
  const { user, has, logout } = useAuth();
  const [menu, setMenu] = useState(false);
  const [bell, setBell] = useState(false);
  const notes = useFetch<Note[]>("/notifications");
  const unread = notes.data?.filter((n) => !n.read).length ?? 0;
  return (
    <div className="min-h-screen md:flex">
      <aside className={`${menu ? "block" : "hidden"} fixed inset-y-0 z-30 w-60 bg-slate-900 p-3 text-slate-300 md:sticky md:top-0 md:block md:h-screen`}>
        <Link to="/" className="mb-4 block px-3 py-2 text-lg font-semibold text-white">ProcureFlow <span className="text-teal-400">AI</span></Link>
        <nav className="space-y-1">
          {NAV.filter((n) => !n.roles || has(...n.roles)).map(({ to, label, icon: Icon }) => (
            <NavLink key={to} to={to} end={to === "/"} onClick={() => setMenu(false)}
              className={({ isActive }) => `flex items-center gap-3 rounded-lg px-3 py-2 text-sm ${isActive ? "bg-brand-600 text-white" : "hover:bg-slate-800"}`}>
              <Icon size={17} />{label}
            </NavLink>
          ))}
        </nav>
      </aside>
      {menu && <div className="fixed inset-0 z-20 bg-black/30 md:hidden" onClick={() => setMenu(false)} />}
      <div className="min-w-0 flex-1">
        <header className="sticky top-0 z-10 flex items-center gap-3 border-b border-slate-200 bg-white px-4 py-3">
          <button className="md:hidden" aria-label="Open menu" onClick={() => setMenu(true)}><Menu /></button>
          <div className="ml-auto text-right">
            <p className="text-sm font-medium">{user?.fullName}</p>
            <p className="text-xs text-slate-500">{user?.roles.join(", ").replaceAll("_", " ")}</p>
          </div>
          <div className="relative">
            <button className="btn-ghost relative" aria-label="Notifications" onClick={() => { setBell(!bell); notes.reload(); }}>
              <Bell size={17} />
              {unread > 0 && <span className="absolute -right-1 -top-1 rounded-full bg-rose-600 px-1.5 text-[10px] text-white">{unread}</span>}
            </button>
            {bell && (
              <div className="absolute right-0 mt-2 max-h-96 w-80 overflow-auto rounded-xl border border-slate-200 bg-white p-2 shadow-xl">
                {!notes.data?.length && <p className="p-3 text-sm text-slate-500">No notifications.</p>}
                {notes.data?.map((n) => (
                  <button key={n.id} className={`block w-full rounded-lg p-3 text-left text-sm hover:bg-slate-50 ${n.read ? "text-slate-500" : ""}`}
                    onClick={() => post(`/notifications/${n.id}/read`).then(notes.reload)}>
                    <b>{n.title}</b><br />{n.message}<br /><span className="text-xs text-slate-400">{dateTime(n.createdAt)}</span>
                  </button>
                ))}
              </div>
            )}
          </div>
          <button className="btn-ghost" aria-label="Sign out" onClick={logout}><LogOut size={17} /></button>
        </header>
        <main className="mx-auto max-w-6xl p-4 md:p-6"><Outlet /></main>
      </div>
    </div>
  );
}
