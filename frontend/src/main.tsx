import { StrictMode, type ReactNode } from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import type { Role } from "./api";
import { AuthProvider, useAuth } from "./auth";
import "./index.css";
import Layout from "./Layout";
import { SettingsPage, Users } from "./pages/Admin";
import { Assistant } from "./pages/Assistant";
import { Forgot, Login, Register, Reset } from "./pages/AuthPages";
import { Analytics, Dashboard } from "./pages/Dashboard";
import { InvoiceDetail, Invoices } from "./pages/Invoices";
import { OrderDetail, Orders } from "./pages/Orders";
import { Compare, RfqDetail, RfqForm, RfqList } from "./pages/Rfqs";
import { SupplierDetail, Suppliers } from "./pages/Suppliers";
import { Approvals, Requests } from "./pages/Work";
import { UiProvider } from "./ui";

/** Hides screens by role. The server enforces the same rules; this is only for usability. */
function Only({ roles, children }: { roles?: Role[]; children: ReactNode }) {
  const { user, has } = useAuth();
  if (!user) return <Navigate to="/login" replace />;
  if (roles && !has(...roles)) return <Navigate to="/" replace />;
  return <>{children}</>;
}

const STAFF: Role[] = ["SUPER_ADMIN", "PROCUREMENT_MANAGER", "FINANCE_MANAGER"];
const TRADE: Role[] = [...STAFF, "SUPPLIER"];
const MANAGE: Role[] = ["SUPER_ADMIN", "PROCUREMENT_MANAGER"];
const page = (path: string, el: ReactNode, roles?: Role[]) => <Route path={path} element={<Only roles={roles}>{el}</Only>} />;

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <BrowserRouter>
      <UiProvider>
        <AuthProvider>
          <Routes>
            <Route path="/login" element={<Login />} />
            <Route path="/register" element={<Register />} />
            <Route path="/forgot-password" element={<Forgot />} />
            <Route path="/reset-password" element={<Reset />} />
            <Route element={<Only><Layout /></Only>}>
              {page("/", <Dashboard />)}
              {page("/requests", <Requests />, [...STAFF, "EMPLOYEE"])}
              {page("/suppliers", <Suppliers />, TRADE)}
              {page("/suppliers/:id", <SupplierDetail />, TRADE)}
              {page("/rfqs", <RfqList />, TRADE)}
              {page("/rfqs/new", <RfqForm />, MANAGE)}
              {page("/rfqs/:id", <RfqDetail />, TRADE)}
              {page("/rfqs/:id/edit", <RfqForm />, MANAGE)}
              {page("/rfqs/:id/compare", <Compare />, STAFF)}
              {page("/orders", <Orders />, TRADE)}
              {page("/orders/:id", <OrderDetail />, TRADE)}
              {page("/invoices", <Invoices />, TRADE)}
              {page("/invoices/:id", <InvoiceDetail />, TRADE)}
              {page("/approvals", <Approvals />, STAFF)}
              {page("/assistant", <Assistant />, STAFF)}
              {page("/analytics", <Analytics />, STAFF)}
              {page("/users", <Users />, ["SUPER_ADMIN"])}
              {page("/settings", <SettingsPage />)}
              <Route path="*" element={<Navigate to="/" replace />} />
            </Route>
          </Routes>
        </AuthProvider>
      </UiProvider>
    </BrowserRouter>
  </StrictMode>,
);
