import { useState } from "react";
import { errorText, post } from "../api";
import { Header, Table, useAction } from "../ui";

type Row = Record<string, unknown>;
type Msg = { role: "user" | "model"; text: string; data?: { tool: string; result: Row[] }[] };
type Rec = { supplierId: number; supplierName: string; score: number; priceScore: number; deliveryScore: number; qualityScore: number; ratingScore: number; reliabilityScore: number; explanation: string };

const EXAMPLES = ["Show the cheapest supplier for laptops", "Which supplier has the best delivery performance?", "Find invoices that do not match their purchase orders", "Summarize our monthly procurement spending", "Find pending purchase orders"];

export function Assistant() {
  const [messages, setMessages] = useState<Msg[]>([]);
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);

  const send = async (message: string) => {
    if (!message.trim() || busy) return;
    const history = messages.map(({ role, text }) => ({ role, text })).slice(-10);
    setMessages((m) => [...m, { role: "user", text: message }]);
    setText("");
    setBusy(true);
    try {
      const a = await post<{ answer: string; data: Msg["data"] }>("/ai/chat", { message, history });
      setMessages((m) => [...m, { role: "model", text: a.answer, data: a.data }]);
    } catch (e) {
      setMessages((m) => [...m, { role: "model", text: errorText(e) }]);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-4">
      <Header title="AI assistant" sub="Reads your procurement data. It cannot approve, pay or change anything." />
      <div className="card space-y-3">
        {!messages.length && <div className="flex flex-wrap gap-2">{EXAMPLES.map((x) => <button key={x} className="btn-ghost" onClick={() => send(x)}>{x}</button>)}</div>}
        {messages.map((m, i) => (
          <div key={i} className={m.role === "user" ? "ml-auto w-fit max-w-[85%] rounded-xl bg-brand-600 px-4 py-2 text-sm text-white" : "space-y-2"}>
            <p className="whitespace-pre-wrap text-sm">{m.text}</p>
            {m.data?.filter((d) => Array.isArray(d.result) && d.result.length).map((d, j) => (
              <details key={j} className="text-xs"><summary className="cursor-pointer text-brand-600">Source data: {d.tool.replaceAll("_", " ")}</summary>
                <Table rows={d.result} columns={Object.keys(d.result[0]).map((k) => [k, (r: Row) => String(r[k] ?? "-")])} />
              </details>
            ))}
          </div>
        ))}
        {busy && <p className="animate-pulse text-sm text-slate-500">Thinking…</p>}
        <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); send(text); }}>
          <input className="input" maxLength={2000} placeholder="Ask about suppliers, invoices or spending" value={text} onChange={(e) => setText(e.target.value)} />
          <button className="btn" disabled={busy}>Send</button>
        </form>
      </div>
      <Recommender />
    </div>
  );
}

function Recommender() {
  const [item, setItem] = useState("");
  const [rows, setRows] = useState<Rec[]>();
  const { busy, run } = useAction();
  return (
    <div className="card space-y-3">
      <h2 className="font-semibold">Supplier recommendation</h2>
      <p className="text-sm text-slate-500">Fixed formula: price 30%, delivery 25%, quality 20%, rating 15%, reliability 10%.</p>
      <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); run(async () => setRows(await post<Rec[]>("/ai/supplier-recommendation", { item }))); }}>
        <input className="input" required placeholder="Product, e.g. laptop" value={item} onChange={(e) => setItem(e.target.value)} />
        <button className="btn" disabled={busy}>Rank</button>
      </form>
      {rows && <Table rows={rows} columns={[
        ["Supplier", (r) => <><b>{r.supplierName}</b><span className="block text-xs text-slate-500">{r.explanation}</span></>],
        ["Score", (r) => r.score], ["Price", (r) => r.priceScore], ["Delivery", (r) => r.deliveryScore], ["Quality", (r) => r.qualityScore], ["Rating", (r) => r.ratingScore], ["Reliability", (r) => r.reliabilityScore],
      ]} />}
    </div>
  );
}
