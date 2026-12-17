import { useState } from 'react';
import { BASE, checkoutUrl, del, get, post, put, S } from '../api';
import { useAuth } from '../auth';
import { Badge, Card, Copy, Err, Field, KV, Modal, Ok, Stat, Table, day, naira, toKobo, useAction, useLoad, when } from '../ui';

export function Links() {
  const list = useLoad(() => get(`${S.identity}/payment-links`), []);
  const plans = useLoad(() => get(`${S.identity}/plans`), []);
  const [show, setShow] = useState(false);
  const [f, setF] = useState<any>({ type: 'REUSABLE', name: '', amount: '', description: '', planId: '', expiresAt: '', maxPayments: '', redirectUrl: '' });
  const a = useAction();
  const set = (k: string) => (e: any) => setF({ ...f, [k]: e.target.value });
  return (
    <>
      <div className="spread"><h1>Payment links</h1><button className="btn" onClick={() => setShow(true)}>New payment link</button></div>
      <Card>
        <Table rows={list.data} empty="No links yet" cols={[
          { h: 'Name', r: (l: any) => <><b>{l.name}</b><div className="muted">{l.description}</div></> },
          { h: 'Type', r: (l: any) => <Badge v={l.type} /> },
          { h: 'Amount', r: (l: any) => l.amount ? naira(l.amount) : 'Customer enters' },
          { h: 'Paid', r: (l: any) => <>{l.paymentsCount}{l.maxPayments ? ` / ${l.maxPayments}` : ''}<div className="muted">{naira(l.totalCollected)}</div></> },
          { h: 'Status', r: (l: any) => <><Badge v={l.status} /> <Badge v={l.mode} /></> },
          { h: 'Link', r: (l: any) => <div className="row"><a href={checkoutUrl(`/pay/${l.code}`)} target="_blank">/pay/{l.code}</a><Copy text={checkoutUrl(`/pay/${l.code}`)} /></div> },
          { h: '', r: (l: any) => l.status === 'ACTIVE'
            ? <button className="btn ghost sm" onClick={() => post(`${S.identity}/payment-links/${l.code}/status`, { status: 'INACTIVE' }).then(list.reload)}>Turn off</button>
            : l.status === 'INACTIVE' ? <button className="btn ghost sm" onClick={() => post(`${S.identity}/payment-links/${l.code}/status`, { status: 'ACTIVE' }).then(list.reload)}>Turn on</button> : null },
        ]} />
      </Card>
      {show && (
        <Modal title="New payment link" onClose={() => setShow(false)}>
          <Err msg={a.error} />
          <Field label="Type"><select value={f.type} onChange={set('type')}>
            <option value="REUSABLE">Reusable (many customers)</option><option value="ONE_TIME">One-time (closes after one payment)</option>
            <option value="SUBSCRIPTION">Subscription (card, charged every period)</option></select></Field>
          <Field label="Name"><input value={f.name} onChange={set('name')} /></Field>
          <Field label="Description"><input value={f.description} onChange={set('description')} /></Field>
          {f.type === 'SUBSCRIPTION' ? (
            <Field label="Plan" hint="Create plans in Plans & subscriptions"><select value={f.planId} onChange={set('planId')}><option value="">Pick a plan</option>
              {plans.data?.filter((p: any) => p.status === 'ACTIVE').map((p: any) => <option key={p.planId} value={p.planId}>{p.name} · {naira(p.amount)} {p.interval}</option>)}</select></Field>
          ) : <Field label="Amount (₦)" hint="Leave empty to let the customer type the amount"><input value={f.amount} onChange={set('amount')} /></Field>}
          <div className="grid g2">
            <Field label="Expires (optional)" hint="No date = never expires"><input type="date" value={f.expiresAt} onChange={set('expiresAt')} /></Field>
            {f.type === 'REUSABLE' && <Field label="Max payments (optional)"><input value={f.maxPayments} onChange={set('maxPayments')} /></Field>}
          </div>
          <Field label="Redirect after payment (optional)"><input value={f.redirectUrl} onChange={set('redirectUrl')} placeholder="https://yourshop.com/thanks" /></Field>
          <button className="btn block" disabled={a.busy} onClick={() => a.run(async () => {
            await post(`${S.identity}/payment-links`, { ...f, amount: f.amount ? toKobo(f.amount) : 0, maxPayments: f.maxPayments || 0 });
            setShow(false);
            list.reload();
          })}>Create link</button>
        </Modal>
      )}
    </>
  );
}

export function Subscriptions() {
  const plans = useLoad(() => get(`${S.identity}/plans`), []);
  const subs = useLoad(() => get(`${S.identity}/subscriptions`), []);
  const [show, setShow] = useState(false);
  const [f, setF] = useState({ name: '', amount: '', interval: 'MONTHLY', totalCharges: '', description: '' });
  const a = useAction();
  const b = useAction();
  const set = (k: string) => (e: any) => setF({ ...f, [k]: e.target.value });
  return (
    <>
      <div className="spread"><h1>Plans & subscriptions</h1><button className="btn" onClick={() => setShow(true)}>New plan</button></div>
      <Card title="Plans">
        <Table rows={plans.data} empty="No plans yet" cols={[
          { h: 'Plan', r: (p: any) => <><b>{p.name}</b><div className="muted mono">{p.planId}</div></> },
          { h: 'Amount', r: (p: any) => naira(p.amount) }, { h: 'Every', r: (p: any) => p.interval },
          { h: 'Number of charges', r: (p: any) => p.totalCharges ?? 'Until cancelled' }, { h: 'Status', r: (p: any) => <Badge v={p.status} /> },
        ]} />
      </Card>
      <Card title="Subscribers">
        <Err msg={b.error} /><Ok msg={b.done} />
        <Table rows={subs.data} empty="No subscribers yet. Share a subscription link." cols={[
          { h: 'Customer', r: (s: any) => <>{s.customerName}<div className="muted">{s.customerEmail}</div></> },
          { h: 'Plan', r: (s: any) => s.planName }, { h: 'Amount', r: (s: any) => naira(s.amount) },
          { h: 'Charges', r: (s: any) => `${s.chargesDone}${s.totalCharges ? ' / ' + s.totalCharges : ''}` },
          { h: 'Card', r: (s: any) => `****${s.cardLast4}` }, { h: 'Next charge', r: (s: any) => s.status === 'ACTIVE' ? when(s.nextChargeAt) : '—' },
          { h: 'Status', r: (s: any) => <Badge v={s.status} /> },
          { h: '', r: (s: any) => s.status === 'ACTIVE' && <div className="row">
            <button className="btn ghost sm" onClick={() => b.run(async () => { await post(`${S.pay}/subscriptions/${s.subscriptionId}/charge-now`); subs.reload(); }, 'Charged')}>Charge now</button>
            <button className="btn ghost sm" onClick={() => b.run(async () => { await post(`${S.identity}/subscriptions/${s.subscriptionId}/cancel`); subs.reload(); })}>Cancel</button></div> },
        ]} />
      </Card>
      {show && (
        <Modal title="New plan" onClose={() => setShow(false)}>
          <Err msg={a.error} />
          <Field label="Name"><input value={f.name} onChange={set('name')} /></Field>
          <Field label="Description"><input value={f.description} onChange={set('description')} /></Field>
          <div className="grid g2">
            <Field label="Amount (₦)"><input value={f.amount} onChange={set('amount')} /></Field>
            <Field label="Charge every"><select value={f.interval} onChange={set('interval')}>{['DAILY', 'WEEKLY', 'MONTHLY', 'QUARTERLY', 'YEARLY'].map((i) => <option key={i}>{i}</option>)}</select></Field>
          </div>
          <Field label="Number of charges" hint="Leave empty to charge until the customer cancels"><input value={f.totalCharges} onChange={set('totalCharges')} /></Field>
          <button className="btn block" disabled={a.busy} onClick={() => a.run(async () => {
            await post(`${S.identity}/plans`, { ...f, amount: toKobo(f.amount), totalCharges: f.totalCharges || 0 });
            setShow(false);
            plans.reload();
          })}>Create plan</button>
        </Modal>
      )}
    </>
  );
}

export function Customers() {
  const list = useLoad(() => get(`${S.identity}/customers`), []);
  const txns = useLoad(() => get(`${S.pay}/transactions`), []);
  const [show, setShow] = useState(false);
  const [open, setOpen] = useState<any>(null);
  const [f, setF] = useState({ firstName: '', lastName: '', email: '', phone: '' });
  const a = useAction();
  const set = (k: string) => (e: any) => setF({ ...f, [k]: e.target.value });
  const spent = (email: string) => (txns.data || []).filter((t: any) => t.customerEmail === email && t.status === 'SUCCESSFUL');
  return (
    <>
      <div className="spread"><h1>Customers</h1><button className="btn" onClick={() => setShow(true)}>Add customer</button></div>
      <Card>
        <Table rows={list.data} onRow={setOpen} cols={[
          { h: 'Name', r: (c: any) => <b>{c.name}</b> }, { h: 'Email', r: (c: any) => c.email }, { h: 'Phone', r: (c: any) => c.phone || '—' },
          { h: 'Payments', r: (c: any) => spent(c.email).length }, { h: 'Spent', cls: 'r', r: (c: any) => naira(spent(c.email).reduce((s: number, t: any) => s + t.amount, 0)) },
          { h: 'Status', r: (c: any) => c.blacklisted ? <Badge v="BLACKLISTED" /> : <Badge v="ACTIVE" /> }, { h: 'Added', r: (c: any) => day(c.createdAt) },
        ]} />
      </Card>
      {show && (
        <Modal title="Add customer" onClose={() => setShow(false)}>
          <Err msg={a.error} />
          <div className="grid g2"><Field label="First name"><input value={f.firstName} onChange={set('firstName')} /></Field>
            <Field label="Last name"><input value={f.lastName} onChange={set('lastName')} /></Field></div>
          <Field label="Email"><input value={f.email} onChange={set('email')} /></Field>
          <Field label="Phone"><input value={f.phone} onChange={set('phone')} /></Field>
          <button className="btn block" disabled={a.busy} onClick={() => a.run(async () => { await post(`${S.identity}/customers`, f); setShow(false); list.reload(); })}>Save</button>
        </Modal>
      )}
      {open && (
        <Modal title={open.name} onClose={() => setOpen(null)} wide>
          <KV rows={[['Customer ID', open.customerId], ['Email', open.email], ['Phone', open.phone], ['Added', day(open.createdAt)]]} />
          <h3 style={{ margin: '16px 0 8px' }}>Payments</h3>
          <Table rows={(txns.data || []).filter((t: any) => t.customerEmail === open.email)} cols={[
            { h: 'Ref', r: (t: any) => <span className="mono">{t.reference}</span> }, { h: 'Amount', r: (t: any) => naira(t.amount) },
            { h: 'Status', r: (t: any) => <Badge v={t.status} /> }, { h: 'Date', r: (t: any) => when(t.createdAt) }]} />
          <div className="row" style={{ marginTop: 14 }}>
            <button className="btn ghost" onClick={() => put(`${S.identity}/customers/${open.customerId}`, { blacklisted: !open.blacklisted }).then((c) => { setOpen(c); list.reload(); })}>
              {open.blacklisted ? 'Remove from blacklist' : 'Blacklist (block payments)'}</button>
          </div>
        </Modal>
      )}
    </>
  );
}

export function Invoices() {
  const list = useLoad(() => get(`${S.invoice}/invoices`), []);
  const [show, setShow] = useState(false);
  const [open, setOpen] = useState<any>(null);
  const [f, setF] = useState<any>({ customerName: '', customerEmail: '', dueDate: '', note: '', applyVat: false, discount: '' });
  const [items, setItems] = useState([{ description: '', quantity: '1', unitPrice: '' }]);
  const a = useAction();
  const b = useAction();
  const set = (k: string) => (e: any) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });
  const sub = items.reduce((s, i) => s + (parseInt(i.quantity) || 0) * toKobo(i.unitPrice), 0);
  const save = (send: boolean) => a.run(async () => {
    await post(`${S.invoice}/invoices`, { ...f, discount: f.discount ? toKobo(f.discount) : 0, send,
      items: items.map((i) => ({ description: i.description, quantity: parseInt(i.quantity) || 1, unitPrice: toKobo(i.unitPrice) })) });
    setShow(false);
    list.reload();
  });
  return (
    <>
      <div className="spread"><h1>Invoices</h1><button className="btn" onClick={() => setShow(true)}>New invoice</button></div>
      <Card>
        <Table rows={list.data} onRow={setOpen} empty="No invoices yet" cols={[
          { h: 'Invoice', r: (i: any) => <span className="mono">{i.invoiceRef}</span> }, { h: 'Customer', r: (i: any) => <>{i.customerName}<div className="muted">{i.customerEmail}</div></> },
          { h: 'Total', cls: 'r', r: (i: any) => naira(i.total) }, { h: 'Due', r: (i: any) => day(i.dueDate) }, { h: 'Status', r: (i: any) => <Badge v={i.status} /> },
          { h: 'Created', r: (i: any) => day(i.createdAt) },
        ]} />
      </Card>
      {show && (
        <Modal title="New invoice" onClose={() => setShow(false)} wide>
          <Err msg={a.error} />
          <div className="grid g3">
            <Field label="Customer name"><input value={f.customerName} onChange={set('customerName')} /></Field>
            <Field label="Customer email"><input value={f.customerEmail} onChange={set('customerEmail')} /></Field>
            <Field label="Due date"><input type="date" value={f.dueDate} onChange={set('dueDate')} /></Field>
          </div>
          {items.map((it, i) => (
            <div className="grid g3" key={i}>
              <Field label={`Item ${i + 1}`}><input value={it.description} onChange={(e) => setItems(items.map((x, j) => j === i ? { ...x, description: e.target.value } : x))} /></Field>
              <Field label="Qty"><input value={it.quantity} onChange={(e) => setItems(items.map((x, j) => j === i ? { ...x, quantity: e.target.value } : x))} /></Field>
              <Field label="Unit price (₦)"><input value={it.unitPrice} onChange={(e) => setItems(items.map((x, j) => j === i ? { ...x, unitPrice: e.target.value } : x))} /></Field>
            </div>
          ))}
          <button className="btn ghost sm" onClick={() => setItems([...items, { description: '', quantity: '1', unitPrice: '' }])}>+ Add item</button>
          <div className="grid g3" style={{ marginTop: 12 }}>
            <Field label="Discount (₦)"><input value={f.discount} onChange={set('discount')} /></Field>
            <label className="field"><span>VAT</span><span className="row"><input type="checkbox" style={{ width: 'auto' }} checked={f.applyVat} onChange={set('applyVat')} /> Add 7.5% VAT</span></label>
            <Field label="Note"><input value={f.note} onChange={set('note')} /></Field>
          </div>
          <p>Subtotal <b>{naira(sub)}</b></p>
          <div className="row"><button className="btn" disabled={a.busy} onClick={() => save(true)}>Create & email</button>
            <button className="btn ghost" disabled={a.busy} onClick={() => save(false)}>Save draft</button></div>
        </Modal>
      )}
      {open && (
        <Modal title={`Invoice ${open.invoiceRef}`} onClose={() => setOpen(null)} wide>
          <Err msg={b.error} /><Ok msg={b.done} />
          <div className="row" style={{ marginBottom: 10 }}><Badge v={open.status} /></div>
          <KV rows={[['Customer', `${open.customerName} · ${open.customerEmail}`], ['Due', day(open.dueDate)], ['Pay link', <a href={open.payUrl} target="_blank">{open.payUrl}</a>],
            ['Payment', open.paymentRef], ['Sent', when(open.sentAt)], ['Reminders', open.remindersSent]]} />
          <Table rows={open.items} cols={[{ h: 'Item', r: (i: any) => i.description }, { h: 'Qty', r: (i: any) => i.quantity },
            { h: 'Price', cls: 'r', r: (i: any) => naira(i.unitPrice) }, { h: 'Amount', cls: 'r', r: (i: any) => naira(i.amount) }]} />
          <p className="r">Subtotal {naira(open.subtotal)} · Discount {naira(open.discount)} · VAT {naira(open.vat)} · <b>Total {naira(open.total)}</b></p>
          {!['PAID', 'CANCELLED'].includes(open.status) && <div className="row">
            <button className="btn" onClick={() => b.run(async () => { setOpen(await post(`${S.invoice}/invoices/${open.invoiceRef}/send`)); list.reload(); }, open.sentAt ? 'Reminder sent' : 'Invoice sent')}>{open.sentAt ? 'Send reminder' : 'Send'}</button>
            <button className="btn ghost" onClick={() => b.run(async () => { setOpen(await post(`${S.invoice}/invoices/${open.invoiceRef}/cancel`)); list.reload(); })}>Cancel invoice</button></div>}
        </Modal>
      )}
    </>
  );
}

export function EvidenceList({ items }: { items: any[] }) {
  if (!items?.length) return <p className="muted">No files.</p>;
  return (
    <div className="grid g2">
      {items.map((e) => (
        <div key={e.id} className="card" style={{ padding: 10 }}>
          <div className="spread"><b>{e.fileName}</b><a href={e.dataUrl} download={e.fileName}>Download</a></div>
          {e.contentType?.startsWith('image/') ? <img src={e.dataUrl} style={{ maxWidth: '100%', marginTop: 8, borderRadius: 6 }} /> : <div className="muted">{e.contentType} · by {e.uploadedBy}</div>}
        </div>
      ))}
    </div>
  );
}

export function Disputes() {
  const list = useLoad(() => get(`${S.dispute}/disputes`), []);
  const [open, setOpen] = useState<any>(null);
  const [resp, setResp] = useState('');
  const [files, setFiles] = useState<any[]>([]);
  const a = useAction();
  const pick = async (fl: FileList | null) => {
    const out: any[] = [];
    for (const f of Array.from(fl || [])) {
      out.push(await new Promise((res) => { const r = new FileReader(); r.onload = () => res({ fileName: f.name, contentType: f.type, dataUrl: r.result }); r.readAsDataURL(f); }));
    }
    setFiles(out);
  };
  const openOne = async (d: any) => setOpen(await get(`${S.dispute}/disputes/${d.disputeRef}`));
  return (
    <>
      <h1>Disputes</h1>
      <div className="hint">When a customer disputes a payment, upload proof (receipt, delivery note, chat) within 3 days. QuickPay reviews and decides. If the customer wins, the amount is refunded from your wallet.</div>
      <Card>
        <Table rows={list.data} onRow={openOne} empty="No disputes. Good." cols={[
          { h: 'Dispute', r: (d: any) => <span className="mono">{d.disputeRef}</span> }, { h: 'Payment', r: (d: any) => <span className="mono">{d.transactionRef}</span> },
          { h: 'Amount', r: (d: any) => naira(d.amount) }, { h: 'Reason', r: (d: any) => d.reason }, { h: 'Status', r: (d: any) => <Badge v={d.status} /> },
          { h: 'Respond by', r: (d: any) => when(d.respondBy) },
        ]} />
      </Card>
      {open && (
        <Modal title={`Dispute ${open.disputeRef}`} onClose={() => setOpen(null)} wide>
          <Err msg={a.error} /><Ok msg={a.done} />
          <KV rows={[['Payment', open.transactionRef], ['Amount', naira(open.amount)], ['Customer', open.customerEmail], ['Category', open.category],
            ['Reason', open.reason], ['Raised by', open.raisedBy], ['Status', <Badge v={open.status} />], ['Decision', open.resolutionNote]]} />
          <h3 style={{ margin: '14px 0 8px' }}>Evidence</h3>
          <EvidenceList items={open.evidence} />
          {['AWAITING_MERCHANT', 'UNDER_REVIEW'].includes(open.status) && (
            <div style={{ marginTop: 14 }}>
              <Field label="Your response"><textarea rows={3} value={resp} onChange={(e) => setResp(e.target.value)} /></Field>
              <Field label="Upload proof (images or PDF, under 2 MB each)"><input type="file" multiple onChange={(e) => pick(e.target.files)} /></Field>
              <div className="row">
                <button className="btn" disabled={a.busy} onClick={() => a.run(async () => { setOpen(await post(`${S.dispute}/disputes/${open.disputeRef}/respond`, { response: resp, evidence: files })); list.reload(); }, 'Sent to QuickPay')}>Send evidence</button>
                <button className="btn ghost" disabled={a.busy} onClick={() => a.run(async () => { setOpen(await post(`${S.dispute}/disputes/${open.disputeRef}/respond`, { accept: true, response: 'Accepted' })); list.reload(); }, 'Accepted, refund on its way')}>Accept and refund</button>
              </div>
            </div>
          )}
        </Modal>
      )}
    </>
  );
}

export function Referral() {
  const r = useLoad(() => get(`${S.identity}/merchant/referral`), []);
  const e = useLoad(() => get(`${S.settle}/referral/earnings`), []);
  const link = `${window.location.origin}/signup?ref=${r.data?.referralCode || ''}`;
  return (
    <>
      <h1>Referral earnings</h1>
      <div className="grid g3">
        <Stat label="Your code" value={<span className="mono">{r.data?.referralCode}</span>} sub={<div className="row"><span className="muted">{link}</span><Copy text={link} /></div>} />
        <Stat label="Businesses referred" value={r.data?.referred?.length ?? 0} />
        <Stat label="Earned" value={naira(e.data?.total)} sub={`${e.data?.referralPercent ?? '0.2'}% of their live payments, paid to your referral wallet`} />
      </div>
      <div className="grid g2">
        <Card title="Who you referred"><Table rows={r.data?.referred} empty="Nobody yet" cols={[{ h: 'Business', r: (m: any) => m.businessName },
          { h: 'KYC', r: (m: any) => <Badge v={m.kycStatus} /> }, { h: 'Joined', r: (m: any) => day(m.joinedAt) }]} /></Card>
        <Card title="Commissions"><Table rows={e.data?.items} empty="No commission yet" cols={[{ h: 'From', r: (i: any) => i.fromMerchant },
          { h: 'Their payment', r: (i: any) => naira(i.transactionAmount) }, { h: 'You earned', cls: 'r', r: (i: any) => naira(i.commission) }, { h: 'Date', r: (i: any) => when(i.createdAt) }]} /></Card>
      </div>
    </>
  );
}

export function ApiKeys() {
  const keys = useLoad(() => get(`${S.identity}/merchant/api-keys`), []);
  const prof = useLoad(() => get(`${S.identity}/merchant/profile`), []);
  const logs = useLoad(() => get(`/merchant-api/v1/logs`), []);
  const hooks = useLoad(() => get(`${S.pay}/webhooks/deliveries`), []);
  const [fresh, setFresh] = useState<any>(null);
  const [wh, setWh] = useState<any>(null);
  const [ips, setIps] = useState<any[] | null>(null);
  const [tab, setTab] = useState('keys');
  const a = useAction();
  const p = prof.data;
  const whv = wh || (p ? { callbackUrl: p.callbackUrl || '', webhookUrl: p.webhookUrl || '' } : null);
  const ipv = ips || p?.ipAllowlist || [];
  return (
    <>
      <h1>API keys & webhooks</h1>
      <div className="tabs">{[['keys', 'Keys'], ['webhooks', 'Webhooks'], ['ips', 'IP allowlist'], ['logs', 'API logs'], ['docs', 'Quick start']].map(([k, l]) =>
        <button key={k} className={tab === k ? 'on' : ''} onClick={() => setTab(k)}>{l}</button>)}</div>
      <Err msg={a.error} /><Ok msg={a.done} />
      {tab === 'keys' && <Card title="Your keys" actions={<>
        <button className="btn ghost sm" onClick={() => a.run(async () => { setFresh(await post(`${S.identity}/merchant/api-keys/regenerate`, { mode: 'TEST' })); keys.reload(); })}>New test keys</button>
        <button className="btn ghost sm" onClick={() => a.run(async () => { setFresh(await post(`${S.identity}/merchant/api-keys/regenerate`, { mode: 'LIVE' })); keys.reload(); })}>New live keys</button></>}>
        {fresh && <div className="alert ok">New {fresh.mode} secret key — copy it now, it will not be shown again:<div className="row" style={{ marginTop: 6 }}><code className="mono">{fresh.secretKey}</code><Copy text={fresh.secretKey} /></div></div>}
        <Table rows={keys.data} cols={[{ h: 'Mode', r: (k: any) => <Badge v={k.mode} /> }, { h: 'Public key', r: (k: any) => <div className="row"><span className="mono">{k.publicKey}</span><Copy text={k.publicKey} /></div> },
          { h: 'Secret key', r: (k: any) => <span className="mono">{k.secretKey}</span> }, { h: 'Created', r: (k: any) => when(k.createdAt) }]} />
      </Card>}
      {tab === 'webhooks' && whv && <Card title="Where we send events">
        <Field label="Callback URL (customer is sent here after paying)"><input value={whv.callbackUrl} onChange={(e) => setWh({ ...whv, callbackUrl: e.target.value })} /></Field>
        <Field label="Webhook URL (your server gets charge.success, refund.processed)" hint="Signed with x-quickpay-signature = HMAC-SHA512(body, your webhook secret)">
          <input value={whv.webhookUrl} onChange={(e) => setWh({ ...whv, webhookUrl: e.target.value })} placeholder="https://yourserver.com/quickpay/webhook" /></Field>
        <button className="btn" onClick={() => a.run(async () => { await put(`${S.identity}/merchant/webhooks`, whv); prof.reload(); }, 'Saved')}>Save</button>
        <h3 style={{ margin: '18px 0 8px' }}>Recent deliveries</h3>
        <Table rows={hooks.data} empty="No webhooks sent yet" cols={[{ h: 'Event', r: (d: any) => d.event }, { h: 'Payment', r: (d: any) => <span className="mono">{d.reference}</span> },
          { h: 'Result', r: (d: any) => <><Badge v={d.success ? 'DELIVERED' : 'FAILED'} /> <span className="muted">{d.statusCode || d.error}</span></> }, { h: 'Tries', r: (d: any) => d.attempts },
          { h: '', r: (d: any) => !d.success && <button className="btn ghost sm" onClick={() => post(`${S.pay}/webhooks/deliveries/${d.id}/retry`).then(hooks.reload)}>Retry</button> }]} />
      </Card>}
      {tab === 'ips' && <Card title="Server IP allowlist (live API calls)">
        <p className="muted">Up to 2 server IPs. Live API calls from any other IP are refused. Label each one so your team knows which server it is.</p>
        {ipv.map((x: any, i: number) => <div className="grid g3" key={i}>
          <Field label={`Server IP ${i + 1}`}><input value={x.ip} onChange={(e) => setIps(ipv.map((y: any, j: number) => j === i ? { ...y, ip: e.target.value } : y))} placeholder="102.89.0.10" /></Field>
          <Field label="Label (what server is this?)"><input value={x.label} onChange={(e) => setIps(ipv.map((y: any, j: number) => j === i ? { ...y, label: e.target.value } : y))} placeholder="Production web server" /></Field>
          <div style={{ paddingTop: 22 }}><button className="btn ghost sm" onClick={() => setIps(ipv.filter((_: any, j: number) => j !== i))}>Remove</button></div></div>)}
        <div className="row">{ipv.length < 2 && <button className="btn ghost" onClick={() => setIps([...ipv, { ip: '', label: '' }])}>+ Add IP</button>}
          <button className="btn" onClick={() => a.run(async () => { await put(`${S.identity}/merchant/ip-allowlist`, { ips: ipv }); setIps(null); prof.reload(); }, 'Allowlist saved')}>Save</button></div>
      </Card>}
      {tab === 'logs' && <Card title="API calls from your server"><Table rows={logs.data} empty="No API calls yet" cols={[
        { h: 'When', r: (l: any) => when(l.createdAt) }, { h: 'Call', r: (l: any) => <span className="mono">{l.method} {l.path}</span> }, { h: 'Mode', r: (l: any) => <Badge v={l.mode} /> },
        { h: 'IP', r: (l: any) => l.ip }, { h: 'Status', r: (l: any) => <Badge v={l.status < 400 ? 'SUCCESSFUL' : 'FAILED'} /> }, { h: 'Time', r: (l: any) => `${l.durationMs} ms` },
        { h: 'Error', r: (l: any) => l.error }]} /></Card>}
      {tab === 'docs' && <Card title="Accept a payment from your website">
        <div className="code">{`curl -X POST ${BASE}/merchant-api/v1/transactions/initialize \\
  -H "Authorization: Bearer sk_test_xxx" -H "Content-Type: application/json" \\
  -d '{"amount": 500000, "email": "buyer@example.com", "reference": "ORDER-1001"}'
# -> data.checkoutUrl : send the customer there

curl ${BASE}/merchant-api/v1/transactions/verify/QP2612...  -H "Authorization: Bearer sk_test_xxx"
# also: GET /merchant-api/v1/transactions · GET /merchant-api/v1/balance · POST /merchant-api/v1/refunds`}</div>
        <p className="muted">Amounts are in kobo (₦5,000 = 500000). Test card 5399 8300 0000 0008, any future expiry, CVV 123, OTP 123456. Declined card: 4000 0000 0000 0002.</p>
      </Card>}
    </>
  );
}

export function Notifications({ onRead }: { onRead: () => void }) {
  const inbox = useLoad(() => get(`${S.notify}/notifications`), []);
  const out = useLoad(() => get(`${S.notify}/notifications/outbox`), []);
  const [tab, setTab] = useState('in');
  return (
    <>
      <div className="spread"><h1>Notifications</h1>
        <button className="btn ghost" onClick={() => post(`${S.notify}/notifications/read-all`).then(() => { inbox.reload(); onRead(); })}>Mark all read</button></div>
      <div className="tabs"><button className={tab === 'in' ? 'on' : ''} onClick={() => setTab('in')}>For you</button>
        <button className={tab === 'out' ? 'on' : ''} onClick={() => setTab('out')}>Emails & SMS sent to your customers</button></div>
      {tab === 'in' ? <Card>{inbox.data?.items?.length ? inbox.data.items.map((n: any) => (
        <div key={n.id} className={`notif ${n.read ? '' : 'unread'}`} onClick={() => post(`${S.notify}/notifications/${n.id}/read`).then(() => { inbox.reload(); onRead(); })}>
          <div className="spread"><b>{n.subject}</b><span className="muted">{when(n.createdAt)}</span></div><div>{n.body}</div></div>)) : <div className="empty">No notifications</div>}</Card>
        : <Card><Table rows={out.data} empty="Nothing sent yet" cols={[{ h: 'When', r: (m: any) => when(m.createdAt) }, { h: 'Channel', r: (m: any) => m.channel },
          { h: 'To', r: (m: any) => m.to }, { h: 'Message', r: (m: any) => <><b>{m.subject}</b><div className="muted">{m.body}</div></> }, { h: 'Status', r: (m: any) => <Badge v={m.status} /> }]} /></Card>}
    </>
  );
}

export function ActivityLog() {
  const list = useLoad(() => get(`${S.audit}/activity-logs`), []);
  return (
    <>
      <h1>Activity log</h1>
      <Card><Err msg={list.error} /><Table rows={list.data} empty="No activity yet" cols={[{ h: 'When', r: (l: any) => when(l.createdAt) },
        { h: 'Who', r: (l: any) => <>{l.actorEmail}<div className="muted">{l.actorRole}</div></> }, { h: 'Action', r: (l: any) => <b>{l.action.replace(/_/g, ' ')}</b> },
        { h: 'Details', r: (l: any) => l.details }, { h: 'Service', r: (l: any) => <span className="muted">{l.sourceService}</span> }]} /></Card>
    </>
  );
}

export function Team() {
  const list = useLoad(() => get(`${S.role}/team/members`), []);
  const roles = useLoad(() => get(`${S.role}/team/roles`), []);
  const [f, setF] = useState({ email: '', firstName: '', lastName: '', teamRole: 'DEVELOPER' });
  const [link, setLink] = useState('');
  const a = useAction();
  const set = (k: string) => (e: any) => setF({ ...f, [k]: e.target.value });
  return (
    <>
      <h1>Team</h1>
      <div className="grid g2">
        <Card title="Invite a team member">
          <Err msg={a.error} />
          {link && <div className="alert ok">Invite emailed. Link: <a href={link}>{link}</a></div>}
          <div className="grid g2"><Field label="First name"><input value={f.firstName} onChange={set('firstName')} /></Field>
            <Field label="Last name"><input value={f.lastName} onChange={set('lastName')} /></Field></div>
          <Field label="Email"><input value={f.email} onChange={set('email')} /></Field>
          <Field label="Role"><select value={f.teamRole} onChange={set('teamRole')}>{['ADMIN', 'DEVELOPER', 'VIEWER'].map((r) => <option key={r}>{r}</option>)}</select></Field>
          <button className="btn" disabled={a.busy} onClick={() => a.run(async () => { const m = await post(`${S.role}/team/invite`, f); setLink(m.inviteLink.replace(/^https?:\/\/[^/]+/, window.location.origin)); list.reload(); })}>Send invite</button>
        </Card>
        <Card title="What each role can do">{roles.data && Object.entries(roles.data).map(([r, ps]: any) => <div key={r} style={{ marginBottom: 8 }}><Badge v={r} /> <span className="muted">{ps.join(' · ')}</span></div>)}</Card>
      </div>
      <Card title="Members">
        <Table rows={list.data} cols={[{ h: 'Name', r: (m: any) => <>{m.name || '—'}<div className="muted">{m.email}</div></> },
          { h: 'Role', r: (m: any) => m.teamRole === 'OWNER' ? <Badge v="OWNER" /> : <select value={m.teamRole} style={{ maxWidth: 140 }} onChange={(e) => put(`${S.role}/team/members/${m.id}/role`, { teamRole: e.target.value }).then(list.reload)}>
            {['ADMIN', 'DEVELOPER', 'VIEWER'].map((r) => <option key={r}>{r}</option>)}</select> },
          { h: 'Status', r: (m: any) => <Badge v={m.status} /> }, { h: 'Joined', r: (m: any) => when(m.joinedAt) },
          { h: '', r: (m: any) => m.teamRole !== 'OWNER' && <button className="btn ghost sm" onClick={() => del(`${S.role}/team/members/${m.id}`).then(list.reload)}>Remove</button> }]} />
      </Card>
    </>
  );
}

export function Settings({ onChange }: { onChange: () => void }) {
  const [tab, setTab] = useState('kyc');
  return (
    <>
      <h1>Settings</h1>
      <div className="tabs">{[['kyc', 'Business & KYC'], ['accounts', 'Settlement accounts'], ['options', 'Payment options'], ['security', 'Security']].map(([k, l]) =>
        <button key={k} className={tab === k ? 'on' : ''} onClick={() => setTab(k)}>{l}</button>)}</div>
      {tab === 'kyc' && <Kyc onChange={onChange} />}
      {tab === 'accounts' && <Accounts />}
      {tab === 'options' && <Options />}
      {tab === 'security' && <Security />}
    </>
  );
}

function Kyc({ onChange }: { onChange: () => void }) {
  const p = useLoad(() => get(`${S.identity}/merchant/profile`), []);
  const [f, setF] = useState<any>({ directorName: '', directorBvn: '', directorNin: '', rcNumber: '', tin: '', address: '', industry: '', website: '', cacDocumentName: '', proofOfAddressName: '', businessType: 'REGISTERED_BUSINESS' });
  const a = useAction();
  const set = (k: string) => (e: any) => setF({ ...f, [k]: e.target.type === 'file' ? e.target.files?.[0]?.name || '' : e.target.value });
  const m = p.data;
  if (!m) return null;
  return (
    <div className="grid g2">
      <Card title="Business">
        <KV rows={[['Business', m.businessName], ['Merchant ID', m.merchantId], ['Email', m.email], ['Phone', m.phone], ['KYC', <Badge v={m.kycStatus} />],
          ['Live payments', m.liveEnabled ? 'On' : 'Off'], ['Director', m.directorName], ['BVN', m.directorBvn ? `${m.directorBvn} ${m.bvnVerified ? '✓ verified' : ''}` : null],
          ['RC number', m.rcNumber], ['Address', m.address], ['CAC document', m.cacDocumentName], ['Review note', m.kycNote]]} />
      </Card>
      {m.kycStatus !== 'APPROVED' && m.kycStatus !== 'PENDING' ? (
        <Card title="Submit KYC">
          <Err msg={a.error} /><Ok msg={a.done} />
          <Field label="Business type"><select value={f.businessType} onChange={set('businessType')}><option value="REGISTERED_BUSINESS">Registered business (CAC)</option><option value="STARTER">Starter / sole trader</option></select></Field>
          <div className="grid g2"><Field label="Director full name"><input value={f.directorName} onChange={set('directorName')} /></Field>
            <Field label="Director BVN" hint="Only the last 4 digits are stored"><input value={f.directorBvn} onChange={set('directorBvn')} maxLength={11} /></Field></div>
          <div className="grid g2"><Field label="Director NIN (optional)"><input value={f.directorNin} onChange={set('directorNin')} maxLength={11} /></Field>
            <Field label="RC number"><input value={f.rcNumber} onChange={set('rcNumber')} /></Field></div>
          <Field label="Business address"><input value={f.address} onChange={set('address')} /></Field>
          <div className="grid g2"><Field label="Industry"><input value={f.industry} onChange={set('industry')} /></Field><Field label="Website"><input value={f.website} onChange={set('website')} /></Field></div>
          <div className="grid g2"><Field label="CAC certificate"><input type="file" onChange={set('cacDocumentName')} /></Field>
            <Field label="Proof of address"><input type="file" onChange={set('proofOfAddressName')} /></Field></div>
          <button className="btn" disabled={a.busy} onClick={() => a.run(async () => { await post(`${S.identity}/merchant/kyc`, f); p.reload(); onChange(); }, 'KYC sent for review')}>Submit for review</button>
        </Card>
      ) : <Card title="KYC"><p>{m.kycStatus === 'PENDING' ? 'Your documents are with QuickPay compliance.' : 'You are verified and can accept live payments.'}</p></Card>}
    </div>
  );
}

function Accounts() {
  const list = useLoad(() => get(`${S.identity}/merchant/settlement-accounts`), []);
  const banks = useLoad(() => get(`${S.payout}/banks`), []);
  const [f, setF] = useState({ bankCode: '090999', accountNumber: '' });
  const a = useAction();
  return (
    <div className="grid g2">
      <Card title="Your settlement accounts">
        <Err msg={a.error} /><Ok msg={a.done} />
        <Table rows={list.data} empty="Add an account to receive settlements" cols={[{ h: 'Bank', r: (x: any) => x.bankName },
          { h: 'Account', r: (x: any) => <>{x.accountNumber}<div className="muted">{x.accountName}</div></> }, { h: 'Speed', r: (x: any) => <Badge v={x.settlementSpeed} /> },
          { h: '', r: (x: any) => x.primary ? <Badge v="PRIMARY" /> : <div className="row"><button className="btn ghost sm" onClick={() => a.run(async () => { await post(`${S.identity}/merchant/settlement-accounts/${x.id}/primary`); list.reload(); })}>Make primary</button>
            <button className="btn ghost sm" onClick={() => a.run(async () => { await del(`${S.identity}/merchant/settlement-accounts/${x.id}`); list.reload(); })}>Remove</button></div> }]} />
      </Card>
      <Card title="Add account">
        <p className="muted">QuickPay MFB accounts settle instantly. Others settle next day at 1:00am.</p>
        <Field label="Bank"><select value={f.bankCode} onChange={(e) => setF({ ...f, bankCode: e.target.value })}>{banks.data?.map((b: any) => <option key={b.code} value={b.code}>{b.name}</option>)}</select></Field>
        <Field label="Account number"><input value={f.accountNumber} maxLength={10} onChange={(e) => setF({ ...f, accountNumber: e.target.value })} /></Field>
        <button className="btn" disabled={a.busy} onClick={() => a.run(async () => { const r = await post(`${S.identity}/merchant/settlement-accounts`, f); list.reload(); a.setDone(`Added ${r.accountName}`); })}>Check name & add</button>
      </Card>
    </div>
  );
}

function Options() {
  const p = useLoad(() => get(`${S.identity}/merchant/profile`), []);
  const [ch, setCh] = useState<string[] | null>(null);
  const a = useAction();
  const cur = ch || p.data?.paymentChannels || [];
  return (
    <Card title="Payment options customers can use">
      <Err msg={a.error} /><Ok msg={a.done} />
      {['CARD', 'TRANSFER', 'USSD', 'WALLET'].map((c) => <label key={c} className="row" style={{ marginBottom: 8 }}>
        <input type="checkbox" style={{ width: 'auto' }} checked={cur.includes(c)} onChange={(e) => setCh(e.target.checked ? [...cur, c] : cur.filter((x: string) => x !== c))} /> {c}</label>)}
      <button className="btn" onClick={() => a.run(async () => { await put(`${S.identity}/merchant/payment-options`, { channels: cur }); p.reload(); }, 'Saved')}>Save</button>
    </Card>
  );
}

function Security() {
  const { signOut } = useAuth();
  const pin = useLoad(() => get(`${S.payout}/payouts/pin`), []);
  const closure = useLoad(() => get(`${S.auth}/auth/account-closure`), []);
  const [pw, setPw] = useState({ currentPassword: '', newPassword: '' });
  const [pf, setPf] = useState({ pin: '', currentPin: '' });
  const [reason, setReason] = useState('');
  const a = useAction();
  return (
    <div className="grid g3">
      <Card title="Password"><Err msg={a.error} /><Ok msg={a.done} />
        <Field label="Current password"><input type="password" value={pw.currentPassword} onChange={(e) => setPw({ ...pw, currentPassword: e.target.value })} /></Field>
        <Field label="New password"><input type="password" value={pw.newPassword} onChange={(e) => setPw({ ...pw, newPassword: e.target.value })} /></Field>
        <button className="btn" onClick={() => a.run(() => post(`${S.auth}/auth/change-password`, pw), 'Password changed')}>Change</button></Card>
      <Card title="Transaction PIN">
        <p className="muted">{pin.data?.hasPin ? 'PIN is set. Needed for every transfer.' : 'No PIN yet. Set one to send money.'}</p>
        {pin.data?.hasPin && <Field label="Current PIN"><input type="password" maxLength={4} value={pf.currentPin} onChange={(e) => setPf({ ...pf, currentPin: e.target.value })} /></Field>}
        <Field label="New 4-digit PIN"><input type="password" maxLength={4} value={pf.pin} onChange={(e) => setPf({ ...pf, pin: e.target.value })} /></Field>
        <button className="btn" onClick={() => a.run(async () => { await post(`${S.payout}/payouts/pin`, pf); pin.reload(); }, 'PIN saved')}>Save PIN</button></Card>
      <Card title="Close account">
        {closure.data?.status === 'CLOSURE_PENDING' ? <p>Closure requested on {when(closure.data.requestedAt)}. QuickPay is reviewing it.</p> : <>
          <p className="muted">Owner only. Pending settlements are paid first, then the account is closed.</p>
          <Field label="Why are you leaving?"><textarea rows={2} value={reason} onChange={(e) => setReason(e.target.value)} /></Field>
          <button className="btn danger" onClick={() => a.run(async () => { await post(`${S.auth}/auth/account-closure`, { reason }); closure.reload(); }, 'Request sent')}>Request closure</button></>}
        <hr style={{ margin: '16px 0', border: 0, borderTop: '1px solid var(--line)' }} />
        <button className="btn ghost" onClick={signOut}>Sign out</button></Card>
    </div>
  );
}

export function Support() {
  const list = useLoad(() => get(`${S.dispute}/support/tickets`), []);
  const [f, setF] = useState({ subject: '', category: 'SETTLEMENT', message: '' });
  const [open, setOpen] = useState<any>(null);
  const [msg, setMsg] = useState('');
  const a = useAction();
  return (
    <>
      <h1>Support</h1>
      <div className="grid g2">
        <Card title="Contact QuickPay"><Err msg={a.error} /><Ok msg={a.done} />
          <Field label="Topic"><select value={f.category} onChange={(e) => setF({ ...f, category: e.target.value })}>{['SETTLEMENT', 'PAYMENTS', 'KYC', 'API', 'OTHER'].map((c) => <option key={c}>{c}</option>)}</select></Field>
          <Field label="Subject"><input value={f.subject} onChange={(e) => setF({ ...f, subject: e.target.value })} /></Field>
          <Field label="Message"><textarea rows={4} value={f.message} onChange={(e) => setF({ ...f, message: e.target.value })} /></Field>
          <button className="btn" onClick={() => a.run(async () => { await post(`${S.dispute}/support/tickets`, f); list.reload(); setF({ ...f, subject: '', message: '' }); }, 'Ticket opened')}>Send</button></Card>
        <Card title="Your tickets"><Table rows={list.data} onRow={setOpen} empty="No tickets" cols={[{ h: 'Ticket', r: (t: any) => <span className="mono">{t.ticketRef}</span> },
          { h: 'Subject', r: (t: any) => t.subject }, { h: 'Status', r: (t: any) => <Badge v={t.status} /> }, { h: 'Updated', r: (t: any) => when(t.updatedAt) }]} /></Card>
      </div>
      {open && <Modal title={`${open.ticketRef} · ${open.subject}`} onClose={() => setOpen(null)}>
        {open.thread.map((m: any, i: number) => <div key={i} className="notif"><b>{m.side === 'QUICKPAY' ? 'QuickPay' : m.by}</b> <span className="muted">{when(m.at)}</span><div>{m.message}</div></div>)}
        <Field label="Reply"><textarea rows={2} value={msg} onChange={(e) => setMsg(e.target.value)} /></Field>
        <button className="btn" onClick={() => post(`${S.dispute}/support/tickets/${open.ticketRef}/reply`, { message: msg }).then((t) => { setOpen(t); setMsg(''); list.reload(); })}>Reply</button>
      </Modal>}
    </>
  );
}
