import { zodResolver } from "@hookform/resolvers/zod";
import { useState, type ReactNode } from "react";
import { useForm } from "react-hook-form";
import { Link, useNavigate } from "react-router-dom";
import { z } from "zod";
import { post } from "../api";
import { useAuth } from "../auth";
import { Field, useAction } from "../ui";

const password = z.string().regex(/^(?=.*[A-Za-z])(?=.*\d).{10,72}$/, "10-72 characters with a letter and a digit");
const email = z.email("Enter a valid email");

const Shell = ({ title, children }: { title: string; children: ReactNode }) => (
  <div className="grid min-h-screen place-items-center p-4">
    <div className="card w-full max-w-sm">
      <p className="text-sm font-semibold text-brand-600">ProcureFlow AI</p>
      <h1 className="mb-4 text-xl font-semibold">{title}</h1>
      {children}
    </div>
  </div>
);

export function Login() {
  const { login } = useAuth();
  const nav = useNavigate();
  const { busy, run } = useAction();
  const schema = z.object({ email, password: z.string().min(1, "Required") });
  const f = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema) });
  return (
    <Shell title="Sign in">
      <form className="space-y-3" onSubmit={f.handleSubmit((v) => run(async () => { await login(v.email, v.password); nav("/"); }))}>
        <Field label="Email" error={f.formState.errors.email?.message}><input className="input" autoComplete="username" {...f.register("email")} /></Field>
        <Field label="Password" error={f.formState.errors.password?.message}><input className="input" type="password" autoComplete="current-password" {...f.register("password")} /></Field>
        <button className="btn w-full" disabled={busy}>Sign in</button>
      </form>
      <div className="mt-4 flex justify-between text-sm text-brand-600"><Link to="/register">Create account</Link><Link to="/forgot-password">Forgot password?</Link></div>
    </Shell>
  );
}

export function Register() {
  const nav = useNavigate();
  const { busy, run } = useAction();
  const schema = z.object({ fullName: z.string().min(1, "Required").max(120), email, password, role: z.enum(["EMPLOYEE", "SUPPLIER"]) });
  const f = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema), defaultValues: { role: "EMPLOYEE" } });
  const e = f.formState.errors;
  return (
    <Shell title="Create account">
      <form className="space-y-3" onSubmit={f.handleSubmit((v) => run(async () => { await post("/auth/register", v); nav("/login"); }, "Account created. Please sign in."))}>
        <Field label="Full name" error={e.fullName?.message}><input className="input" {...f.register("fullName")} /></Field>
        <Field label="Email" error={e.email?.message}><input className="input" {...f.register("email")} /></Field>
        <Field label="Password" error={e.password?.message}><input className="input" type="password" autoComplete="new-password" {...f.register("password")} /></Field>
        <Field label="I am a"><select className="input" {...f.register("role")}><option value="EMPLOYEE">Employee</option><option value="SUPPLIER">Supplier</option></select></Field>
        <button className="btn w-full" disabled={busy}>Register</button>
      </form>
      <Link to="/login" className="mt-4 block text-sm text-brand-600">Back to sign in</Link>
    </Shell>
  );
}

export function Forgot() {
  const { busy, run } = useAction();
  const [value, setValue] = useState("");
  return (
    <Shell title="Reset password">
      <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); run(() => post("/auth/forgot-password", { email: value }), "If the account exists, a link has been emailed."); }}>
        <Field label="Email"><input className="input" type="email" required value={value} onChange={(e) => setValue(e.target.value)} /></Field>
        <button className="btn w-full" disabled={busy}>Send reset link</button>
      </form>
      <Link to="/login" className="mt-4 block text-sm text-brand-600">Back to sign in</Link>
    </Shell>
  );
}

export function Reset() {
  const nav = useNavigate();
  const { busy, run } = useAction();
  const [value, setValue] = useState("");
  // The token is in the URL fragment, which browsers never send to servers or logs.
  const token = new URLSearchParams(window.location.hash.slice(1)).get("token") ?? "";
  return (
    <Shell title="Choose a new password">
      <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); run(async () => { await post("/auth/reset-password", { token, password: value }); nav("/login"); }, "Password updated"); }}>
        <Field label="New password"><input className="input" type="password" required minLength={10} value={value} onChange={(e) => setValue(e.target.value)} /></Field>
        <button className="btn w-full" disabled={busy || !token}>Update password</button>
      </form>
    </Shell>
  );
}
