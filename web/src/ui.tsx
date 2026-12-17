import { ReactNode, useCallback, useEffect, useState } from 'react';

export const naira = (kobo: number | null | undefined) =>
  kobo == null ? '—' : (kobo < 0 ? '−₦' : '₦') + (Math.abs(kobo) / 100).toLocaleString('en-NG', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

export const when = (iso?: string | null) =>
  iso ? new Date(iso).toLocaleString('en-NG', { dateStyle: 'medium', timeStyle: 'short' }) : '—';

export const day = (iso?: string | null) => (iso ? new Date(iso).toLocaleDateString('en-NG', { dateStyle: 'medium' }) : '—');

export const toKobo = (v: string) => Math.round(parseFloat((v || '0').replace(/,/g, '')) * 100);

export function useLoad<T>(fn: () => Promise<T>, deps: unknown[] = []) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const load = useCallback(async () => {
    setLoading(true);
    try {
      setData(await fn());
      setError('');
    } catch (e: any) {
      setError(e.message);
    } finally {
      setLoading(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  useEffect(() => {
    load();
  }, [load]);
  return { data, error, loading, reload: load, setData };
}

const TONES: Record<string, string> = {
  SUCCESSFUL: 'green', SETTLED: 'green', ACTIVE: 'green', APPROVED: 'green', PAID: 'green', UP: 'green', DELIVERED: 'green',
  PROCESSED: 'green', RESOLVED_MERCHANT_WON: 'green', ANSWERED: 'green', COMPLETED: 'blue', LIVE: 'green', INSTANT: 'green',
  PENDING: 'amber', IN_WALLET: 'amber', OTP_REQUIRED: 'amber', AWAITING_TRANSFER: 'amber', AWAITING_USSD: 'amber', SENT: 'blue',
  QUEUED: 'amber', 'T+1': 'blue', INVITED: 'amber', AWAITING_MERCHANT: 'amber', UNDER_REVIEW: 'amber', HELD_FOR_REVIEW: 'amber',
  OPEN: 'amber', RETRYING: 'amber', PENDING_VERIFICATION: 'amber', CLOSURE_PENDING: 'amber', NOT_DUE: 'grey', TEST: 'grey',
  FAILED: 'red', DECLINED: 'red', REJECTED: 'red', CANCELLED: 'grey', ABANDONED: 'grey', REFUNDED: 'purple', PARTIALLY_REFUNDED: 'purple',
  RESOLVED_CUSTOMER_WON: 'purple', MERCHANT_ACCEPTED: 'purple', OVERDUE: 'red', DOWN: 'red', CLOSED: 'grey', DISABLED: 'grey',
  REMOVED: 'grey', NOT_STARTED: 'grey', DRAFT: 'grey', HELD: 'amber', PAST_DUE: 'red',
};

export function Badge({ v }: { v?: string | null }) {
  if (!v) return <span className="muted">—</span>;
  return <span className={`badge ${TONES[v] || 'grey'}`}>{v.replace(/_/g, ' ')}</span>;
}

export function Card({ title, children, actions }: { title?: ReactNode; children: ReactNode; actions?: ReactNode }) {
  return (
    <section className="card">
      {(title || actions) && (
        <header className="card-h">
          <h3>{title}</h3>
          <div className="row">{actions}</div>
        </header>
      )}
      {children}
    </section>
  );
}

export function Stat({ label, value, sub }: { label: string; value: ReactNode; sub?: ReactNode }) {
  return (
    <div className="stat">
      <div className="stat-l">{label}</div>
      <div className="stat-v">{value}</div>
      {sub && <div className="stat-s">{sub}</div>}
    </div>
  );
}

export type Col<T> = { h: string; r: (row: T) => ReactNode; cls?: string };

export function Table<T>({ rows, cols, empty = 'Nothing here yet', onRow }: { rows: T[] | null | undefined; cols: Col<T>[]; empty?: string; onRow?: (r: T) => void }) {
  if (!rows) return <Loading />;
  if (!rows.length) return <div className="empty">{empty}</div>;
  return (
    <div className="tbl-wrap">
      <table className="tbl">
        <thead>
          <tr>{cols.map((c) => <th key={c.h} className={c.cls}>{c.h}</th>)}</tr>
        </thead>
        <tbody>
          {rows.map((r, i) => (
            <tr key={i} onClick={onRow ? () => onRow(r) : undefined} className={onRow ? 'click' : ''}>
              {cols.map((c) => <td key={c.h} className={c.cls}>{c.r(r)}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export const Loading = () => <div className="empty">Loading…</div>;

export function Err({ msg }: { msg?: string }) {
  return msg ? <div className="alert err">{msg}</div> : null;
}

export function Ok({ msg }: { msg?: string }) {
  return msg ? <div className="alert ok">{msg}</div> : null;
}

export function Modal({ title, onClose, children, wide }: { title: string; onClose: () => void; children: ReactNode; wide?: boolean }) {
  return (
    <div className="modal-bg" onClick={onClose}>
      <div className={`modal ${wide ? 'wide' : ''}`} onClick={(e) => e.stopPropagation()}>
        <header className="card-h">
          <h3>{title}</h3>
          <button className="btn ghost sm" onClick={onClose}>✕</button>
        </header>
        {children}
      </div>
    </div>
  );
}

export function Field({ label, children, hint }: { label: string; children: ReactNode; hint?: ReactNode }) {
  return (
    <label className="field">
      <span>{label}</span>
      {children}
      {hint && <small className="muted">{hint}</small>}
    </label>
  );
}

/** Runs an async action with busy + error state. */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [done, setDone] = useState('');
  const run = async (fn: () => Promise<unknown>, okMsg = '') => {
    setBusy(true);
    setError('');
    setDone('');
    try {
      await fn();
      if (okMsg) setDone(okMsg);
      return true;
    } catch (e: any) {
      setError(e.message);
      return false;
    } finally {
      setBusy(false);
    }
  };
  return { busy, error, done, run, setError, setDone };
}

export function Bars({ data, label = (d: any) => d.date.slice(5), value = (d: any) => d.volume }: { data: any[]; label?: (d: any) => string; value?: (d: any) => number }) {
  const max = Math.max(1, ...data.map(value));
  return (
    <div className="bars">
      {data.map((d, i) => (
        <div className="bar-col" key={i} title={`${label(d)}: ${naira(value(d))}`}>
          <div className="bar" style={{ height: `${Math.max(2, (value(d) / max) * 100)}%` }} />
          <span>{label(d)}</span>
        </div>
      ))}
    </div>
  );
}

export function Copy({ text }: { text: string }) {
  const [c, setC] = useState(false);
  return (
    <button
      className="btn ghost sm"
      onClick={(e) => {
        e.stopPropagation();
        navigator.clipboard.writeText(text);
        setC(true);
        setTimeout(() => setC(false), 1200);
      }}
    >
      {c ? 'Copied' : 'Copy'}
    </button>
  );
}

export function KV({ rows }: { rows: [string, ReactNode][] }) {
  return (
    <dl className="kv">
      {rows.map(([k, v]) => (
        <div key={k}>
          <dt>{k}</dt>
          <dd>{v ?? '—'}</dd>
        </div>
      ))}
    </dl>
  );
}
