import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { get, post, S } from '../api';
import { Err, Field, Loading, naira, useAction, when } from '../ui';

function Frame({ business, amount, sub, children }: { business?: string; amount?: number | null; sub?: string; children: React.ReactNode }) {
  return (
    <div className="pay-wrap">
      <div className="pay">
        <div className="pay-h">
          <div className="spread"><span style={{ opacity: .8 }}>{business || 'QuickPay checkout'}</span><img src="/mark.svg" width={26} /></div>
          {amount != null && <div className="amt">{naira(amount)}</div>}
          {sub && <div style={{ opacity: .8, marginTop: 4 }}>{sub}</div>}
        </div>
        <div className="pay-b">{children}</div>
        <div className="secure">🔒 Secured by QuickPay · Test card 5399 8300 0000 0008 · OTP 123456</div>
      </div>
    </div>
  );
}

const LABEL: Record<string, string> = { CARD: 'Card', TRANSFER: 'Transfer', USSD: 'USSD', WALLET: 'QuickPay wallet' };

function PayBox({ start }: { start: any }) {
  const [t, setT] = useState<any>(start);
  const [ch, setCh] = useState<string>(start.channels?.[0] || 'CARD');
  const [card, setCard] = useState({ pan: '', expiry: '', cvv: '' });
  const [otp, setOtp] = useState('');
  const [phone, setPhone] = useState('');
  const [bank, setBank] = useState('GTB');
  const a = useAction();
  const base = `${S.pay}/checkout/transactions/${t.reference}`;
  const go = (fn: () => Promise<any>) => a.run(async () => setT(await fn()));

  if (t.status === 'SUCCESSFUL') return <Receipt t={t} />;
  if (['ABANDONED', 'REFUNDED'].includes(t.status)) return <p>This payment is {t.status.toLowerCase()}.</p>;
  return (
    <>
      <Err msg={a.error || (t.status === 'FAILED' ? t.failureReason : '')} />
      {t.status === 'OTP_REQUIRED' ? (
        <>
          <p>Enter the OTP sent to your phone to approve {naira(t.amount)}.</p>
          <Field label="OTP"><input value={otp} onChange={(e) => setOtp(e.target.value)} maxLength={6} autoFocus /></Field>
          <button className="btn block" disabled={a.busy} onClick={() => go(() => post(`${base}/otp`, { otp }))}>{a.busy ? 'Approving…' : 'Approve payment'}</button>
        </>
      ) : t.status === 'AWAITING_TRANSFER' ? (
        <>
          <p>Transfer exactly <b>{naira(t.amount)}</b> to this one-time account:</p>
          <div className="card" style={{ textAlign: 'center', margin: '10px 0' }}><div className="muted">{t.transferBankName}</div>
            <div style={{ fontSize: 26, fontWeight: 800, letterSpacing: 2 }}>{t.transferAccountNumber}</div><div className="muted">{t.businessName} via QuickPay</div></div>
          <p className="muted">We confirm as soon as the bank tells us. Demo: press the button to act as the bank.</p>
          <button className="btn block" disabled={a.busy} onClick={() => go(() => post(`${base}/confirm`))}>I have sent the money</button>
        </>
      ) : t.status === 'AWAITING_USSD' ? (
        <>
          <p>Dial this code on the phone linked to your bank account:</p>
          <div className="card" style={{ textAlign: 'center', margin: '10px 0', fontSize: 24, fontWeight: 800 }}>{t.ussdCode}</div>
          <button className="btn block" disabled={a.busy} onClick={() => go(() => post(`${base}/confirm`))}>I have completed the USSD payment</button>
        </>
      ) : (
        <>
          <div className="chan">{(t.channels || []).map((c: string) => <button key={c} className={ch === c ? 'on' : ''} onClick={() => setCh(c)}>{LABEL[c] || c}</button>)}</div>
          {ch === 'CARD' && <>
            <Field label="Card number"><input value={card.pan} onChange={(e) => setCard({ ...card, pan: e.target.value })} placeholder="5399 8300 0000 0008" inputMode="numeric" /></Field>
            <div className="grid g2"><Field label="Expiry"><input value={card.expiry} onChange={(e) => setCard({ ...card, expiry: e.target.value })} placeholder="MM/YY" /></Field>
              <Field label="CVV"><input value={card.cvv} onChange={(e) => setCard({ ...card, cvv: e.target.value })} placeholder="123" maxLength={4} /></Field></div>
            <button className="btn block" disabled={a.busy} onClick={() => go(() => post(`${base}/card`, card))}>Pay {naira(t.amount)}</button>
          </>}
          {ch === 'TRANSFER' && <button className="btn block" disabled={a.busy} onClick={() => go(() => post(`${base}/transfer`))}>Get account to pay into</button>}
          {ch === 'USSD' && <><Field label="Your bank"><select value={bank} onChange={(e) => setBank(e.target.value)}><option value="GTB">GTBank *737#</option><option value="ACCESS">Access *901#</option>
            <option value="ZENITH">Zenith *966#</option><option value="UBA">UBA *919#</option></select></Field>
            <button className="btn block" disabled={a.busy} onClick={() => go(() => post(`${base}/ussd`, { bank }))}>Get USSD code</button></>}
          {ch === 'WALLET' && <><Field label="QuickPay wallet phone number"><input value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="080..." /></Field>
            <button className="btn block" disabled={a.busy} onClick={() => go(() => post(`${base}/wallet`, { phone }))}>Pay with wallet</button></>}
          <button className="btn ghost block" style={{ marginTop: 8 }} onClick={() => go(() => post(`${base}/cancel`))}>Cancel</button>
        </>
      )}
    </>
  );
}

function Receipt({ t }: { t: any }) {
  const [report, setReport] = useState(false);
  const [reason, setReason] = useState('');
  const a = useAction();
  useEffect(() => {
    if (t.redirectUrl) {
      const id = setTimeout(() => { window.location.href = `${t.redirectUrl}${t.redirectUrl.includes('?') ? '&' : '?'}reference=${t.reference}`; }, 4000);
      return () => clearTimeout(id);
    }
  }, [t]);
  return (
    <div className="big-ok">
      <div className="tick">✓</div>
      <h2>Payment successful</h2>
      <p>{naira(t.amount)} paid to <b>{t.businessName}</b></p>
      <p className="muted">Reference <span className="mono">{t.reference}</span><br />{t.channel} {t.cardLast4 ? `****${t.cardLast4}` : ''} · {when(t.paidAt)}</p>
      {t.source === 'SUBSCRIPTION_LINK' && <p className="alert ok">Your subscription is active. Your card will be charged automatically each period.</p>}
      <p className="muted">A receipt was sent to {t.customerEmail}.</p>
      {t.redirectUrl && <p className="muted">Taking you back to the shop…</p>}
      {!report ? <button className="btn ghost sm" onClick={() => setReport(true)}>Problem with this payment?</button> : (
        <div style={{ textAlign: 'left' }}>
          <Err msg={a.error} />{a.done ? <div className="alert ok">{a.done}</div> : <>
            <Field label="What went wrong?"><textarea rows={3} value={reason} onChange={(e) => setReason(e.target.value)} /></Field>
            <button className="btn block" disabled={a.busy} onClick={() => a.run(() => post(`${S.dispute}/public/disputes`, { transactionRef: t.reference, email: t.customerEmail, reason, category: 'NOT_RECEIVED' }),
              'Dispute opened. We have asked the business to respond and will email you.')}>Open a dispute</button></>}
        </div>
      )}
    </div>
  );
}

function Who({ onGo, needAmount, busy, error }: { onGo: (f: any) => void; needAmount?: boolean; busy: boolean; error: string }) {
  const [f, setF] = useState({ name: '', email: '', phone: '', amount: '' });
  return (
    <>
      <Err msg={error} />
      {needAmount && <Field label="Amount (₦)"><input value={f.amount} onChange={(e) => setF({ ...f, amount: e.target.value })} /></Field>}
      <Field label="Full name"><input value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} /></Field>
      <Field label="Email"><input type="email" value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} /></Field>
      <Field label="Phone"><input value={f.phone} onChange={(e) => setF({ ...f, phone: e.target.value })} /></Field>
      <button className="btn block" disabled={busy} onClick={() => onGo(f)}>Continue</button>
    </>
  );
}

export function LinkPay() {
  const { code } = useParams();
  const [link, setLink] = useState<any>(null);
  const [err, setErr] = useState('');
  const [txn, setTxn] = useState<any>(null);
  const a = useAction();
  useEffect(() => { get(`${S.identity}/checkout/links/${code}`).then(setLink).catch((e) => setErr(e.message)); }, [code]);
  if (err) return <Frame><Err msg={err} /></Frame>;
  if (!link) return <Frame><Loading /></Frame>;
  const amount = txn?.amount ?? link.amount;
  const sub = link.plan ? `${link.name} · ${link.plan.interval.toLowerCase()} until you cancel${link.plan.totalCharges ? ` (${link.plan.totalCharges} times)` : ''}` : link.name;
  return (
    <Frame business={link.businessName} amount={amount} sub={sub}>
      {link.description && <p className="muted">{link.description}</p>}
      {!link.payable ? <Err msg={link.problem} /> : txn ? <PayBox start={txn} /> :
        <Who needAmount={!link.amount} busy={a.busy} error={a.error} onGo={(f) => a.run(async () => setTxn(await post(`${S.pay}/checkout/initiate`, {
          linkCode: code, email: f.email, name: f.name, phone: f.phone, amount: f.amount ? Math.round(parseFloat(f.amount) * 100) : 0 })))} />}
      {link.mode === 'TEST' && <p className="hint" style={{ marginTop: 10 }}>Test mode: no real money moves.</p>}
    </Frame>
  );
}

export function InvoicePay() {
  const { ref } = useParams();
  const [inv, setInv] = useState<any>(null);
  const [err, setErr] = useState('');
  const [txn, setTxn] = useState<any>(null);
  const a = useAction();
  useEffect(() => { get(`${S.invoice}/public/invoices/${ref}`).then(setInv).catch((e) => setErr(e.message)); }, [ref]);
  if (err) return <Frame><Err msg={err} /></Frame>;
  if (!inv) return <Frame><Loading /></Frame>;
  return (
    <Frame business={inv.businessName} amount={inv.total} sub={`Invoice ${inv.invoiceRef} · due ${inv.dueDate}`}>
      <table className="tbl" style={{ marginBottom: 12 }}><tbody>{inv.items.map((i: any, k: number) => <tr key={k}><td>{i.description} × {i.quantity}</td><td className="r">{naira(i.amount)}</td></tr>)}
        {inv.discount > 0 && <tr><td>Discount</td><td className="r">−{naira(inv.discount)}</td></tr>}{inv.vat > 0 && <tr><td>VAT 7.5%</td><td className="r">{naira(inv.vat)}</td></tr>}</tbody></table>
      {inv.status === 'PAID' ? <div className="alert ok">This invoice is paid. Thank you.</div> : inv.status === 'CANCELLED' ? <Err msg="This invoice was cancelled" /> :
        txn ? <PayBox start={txn} /> : <button className="btn block" disabled={a.busy} onClick={() => a.run(async () => setTxn(await post(`${S.pay}/checkout/initiate`,
          { invoiceRef: ref, email: inv.customerEmail, name: inv.customerName })))}>Pay {naira(inv.total)}</button>}
      <Err msg={a.error} />
    </Frame>
  );
}

export function ApiCheckout() {
  const { ref } = useParams();
  const [t, setT] = useState<any>(null);
  const [err, setErr] = useState('');
  useEffect(() => { get(`${S.pay}/checkout/transactions/${ref}`).then(setT).catch((e) => setErr(e.message)); }, [ref]);
  if (err) return <Frame><Err msg={err} /></Frame>;
  if (!t) return <Frame><Loading /></Frame>;
  return <Frame business={t.businessName} amount={t.amount} sub={t.customerEmail}><PayBox start={t} /></Frame>;
}
