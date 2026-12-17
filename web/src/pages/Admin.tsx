import { useState } from 'react';
import { NavLink, Navigate, Route, Routes } from 'react-router-dom';
import { download, get, post, put, S } from '../api';
import { useAuth } from '../auth';
import { Badge, Bars, Card, Err, Field, KV, Modal, Ok, Stat, Table, day, naira, useAction, useLoad, when } from '../ui';
import { TxnDetail, TxnTable } from './Merchant';
import { EvidenceList } from './MerchantMore';

const NAV: [string, string][] = [
  ['', 'Overview'], ['#', 'Merchants'], ['merchants', 'Merchants & KYC'], ['closures', 'Account closures'], ['users', 'Users'],
  ['#', 'Money'], ['transactions', 'Transactions'], ['settlements', 'Settlements & T+1'], ['payouts', 'Payouts'], ['pricing', 'Pricing'],
  ['#', 'Risk & support'], ['disputes', 'Disputes'], ['tickets', 'Support tickets'],
  ['#', 'Platform'], ['notifications', 'Notifications sent'], ['activity', 'Activity log'], ['system', 'Services & events'],
];

export function AdminApp() {
  const { user, signOut } = useAuth();
  return (
    <div className="shell">
      <aside className="side">
        <div className="brand"><img src="/mark.svg" />QuickPay Admin</div>
        {NAV.map(([to, l], i) => to === '#' ? <div key={i} className="sec">{l}</div> : <NavLink key={to} to={`/admin/${to}`} end={to === ''}>{l}</NavLink>)}
      </aside>
      <div className="main">
        <div className="top"><b>QuickPay operations</b><div className="row"><span className="muted">{user?.email}</span><button className="btn ghost sm" onClick={signOut}>Sign out</button></div></div>
        <div className="content">
          <Routes>
            <Route index element={<Overview />} />
            <Route path="merchants" element={<Merchants />} />
            <Route path="closures" element={<Closures />} />
            <Route path="users" element={<Users />} />
            <Route path="transactions" element={<Transactions />} />
            <Route path="settlements" element={<Settlements />} />
            <Route path="payouts" element={<Payouts />} />
            <Route path="pricing" element={<Pricing />} />
            <Route path="disputes" element={<Disputes />} />
            <Route path="tickets" element={<Tickets />} />
            <Route path="notifications" element={<Notifications />} />
            <Route path="activity" element={<Activity />} />
            <Route path="system" element={<SystemPage />} />
            <Route path="*" element={<Navigate to="/admin" replace />} />
          </Routes>
        </div>
      </div>
    </div>
  );
}

function Overview() {
  const d = useLoad(() => get(`${S.audit}/admin/dashboard`), []);
  const x = d.data;
  return (
    <>
      <div className="spread"><h1>Overview</h1><button className="btn ghost" onClick={() => download(`${S.audit}/admin/reports/transactions.csv`, 'quickpay-all-transactions.csv')}>Export all transactions</button></div>
      <Err msg={d.error} />
      <div className="grid g4">
        <Stat label="Payment volume" value={naira(x?.transactions?.totalVolume)} sub={`${x?.transactions?.successfulCount ?? 0} successful · ${x?.transactions?.successRate ?? 0}% success`} />
        <Stat label="Fee income" value={naira(x?.revenue?.feeIncome)} sub={`Referral paid ${naira(x?.revenue?.referralPaid)}`} />
        <Stat label="Net revenue" value={naira(x?.revenue?.netRevenue)} sub="Fees minus referral commission" />
        <Stat label="Merchants" value={x?.merchants ?? '—'} sub={`${x?.liveMerchants ?? 0} live · ${x?.kycPending ?? 0} KYC waiting`} />
      </div>
      <div className="grid g3">
        <Stat label="Settled to merchants" value={naira(x?.revenue?.settledToMerchants)} />
        <Stat label="Waiting for payout" value={naira(x?.revenue?.awaitingPayout)} />
        <Stat label="Refunded" value={naira(x?.transactions?.refunded)} />
      </div>
      <div className="grid g2">
        <Card title="Transaction volume, last 14 days">{x && <Bars data={x.transactions.daily} />}</Card>
        <Card title="Volume by merchant"><Table rows={x ? Object.entries(x.transactions.byMerchant || {}) : null} empty="No payments yet" cols={[
          { h: 'Merchant', r: (r: any) => r[0] }, { h: 'Volume', cls: 'r', r: (r: any) => naira(r[1]) }]} /></Card>
      </div>
      <Card title="Latest activity"><Table rows={x?.recentActivity} cols={[{ h: 'When', r: (l: any) => when(l.createdAt) }, { h: 'Merchant', r: (l: any) => l.merchantId || '—' },
        { h: 'Who', r: (l: any) => l.actorEmail }, { h: 'Action', r: (l: any) => l.action.replace(/_/g, ' ') }, { h: 'Details', r: (l: any) => l.details }]} /></Card>
    </>
  );
}

function Merchants() {
  const list = useLoad(() => get(`${S.identity}/admin/merchants`), []);
  const [open, setOpen] = useState<any>(null);
  const [filter, setFilter] = useState('');
  return (
    <>
      <h1>Merchants & KYC</h1>
      <div className="row"><select value={filter} onChange={(e) => setFilter(e.target.value)} style={{ maxWidth: 220 }}><option value="">All</option><option value="PENDING">KYC waiting for review</option>
        <option value="APPROVED">Approved</option><option value="NOT_STARTED">Not started</option></select></div>
      <Card><Table rows={list.data?.filter((m: any) => !filter || m.kycStatus === filter)} onRow={(m: any) => get(`${S.identity}/admin/merchants/${m.merchantId}`).then(setOpen)} cols={[
        { h: 'Business', r: (m: any) => <><b>{m.businessName}</b><div className="muted mono">{m.merchantId}</div></> }, { h: 'Owner', r: (m: any) => <>{m.ownerName}<div className="muted">{m.email}</div></> },
        { h: 'KYC', r: (m: any) => <Badge v={m.kycStatus} /> }, { h: 'Live', r: (m: any) => m.liveEnabled ? 'Yes' : 'No' }, { h: 'Status', r: (m: any) => <Badge v={m.status} /> },
        { h: 'Referred by', r: (m: any) => m.referredBy || '—' }, { h: 'Joined', r: (m: any) => day(m.createdAt) }]} /></Card>
      {open && <MerchantDetail m={open} onClose={() => setOpen(null)} onChange={(m: any) => { setOpen(m); list.reload(); }} />}
    </>
  );
}

function MerchantDetail({ m, onClose, onChange }: { m: any; onClose: () => void; onChange: (m: any) => void }) {
  const [note, setNote] = useState('');
  const [fee, setFee] = useState('');
  const a = useAction();
  const txns = useLoad(() => get(`${S.pay}/admin/transactions?q=`), []);
  return (
    <Modal title={m.businessName} onClose={onClose} wide>
      <Err msg={a.error} /><Ok msg={a.done} />
      <KV rows={[['Merchant ID', m.merchantId], ['Owner', `${m.ownerName} · ${m.email} · ${m.phone}`], ['KYC', <Badge v={m.kycStatus} />], ['Submitted', when(m.kycSubmittedAt)],
        ['Business type', m.businessType], ['RC number', m.rcNumber], ['Director', m.directorName], ['BVN', `${m.directorBvn || '—'} ${m.bvnVerified ? '✓ verified' : ''}`],
        ['NIN', m.directorNin], ['Address', m.address], ['CAC document', m.cacDocumentName], ['Proof of address', m.proofOfAddressName],
        ['Settlement', (m.settlementAccounts || []).map((x: any) => `${x.bankName} ${x.accountNumber} (${x.settlementSpeed})`).join(', ') || 'None'],
        ['Referral code', m.referralCode], ['Note', m.kycNote]]} />
      {m.kycStatus === 'PENDING' && <div style={{ marginTop: 14 }}>
        <Field label="Review note"><input value={note} onChange={(e) => setNote(e.target.value)} /></Field>
        <div className="row"><button className="btn green" onClick={() => a.run(async () => onChange(await post(`${S.identity}/admin/merchants/${m.merchantId}/kyc/approve`, { note })), 'Approved, live keys issued')}>Approve KYC</button>
          <button className="btn danger" onClick={() => a.run(async () => onChange(await post(`${S.identity}/admin/merchants/${m.merchantId}/kyc/reject`, { note: note || 'Documents unclear' })), 'Rejected')}>Reject</button></div></div>}
      <div className="grid g2" style={{ marginTop: 14 }}>
        <div><Field label="Custom fee % for this merchant" hint="Default is 1.5%"><input value={fee} onChange={(e) => setFee(e.target.value)} placeholder="1.2" /></Field>
          <button className="btn ghost" onClick={() => a.run(() => put(`${S.settle}/admin/pricing/${m.merchantId}`, { feePercent: fee }), 'Pricing saved')}>Save fee</button></div>
        <div><Field label="Account status"><span /></Field>
          {m.status === 'ACTIVE' ? <button className="btn danger" onClick={() => a.run(async () => { await post(`${S.identity}/admin/merchants/${m.merchantId}/status`, { status: 'SUSPENDED' }); onChange({ ...m, status: 'SUSPENDED' }); }, 'Suspended')}>Suspend merchant</button>
            : <button className="btn" onClick={() => a.run(async () => { await post(`${S.identity}/admin/merchants/${m.merchantId}/status`, { status: 'ACTIVE' }); onChange({ ...m, status: 'ACTIVE' }); }, 'Reactivated')}>Reactivate</button>}</div>
      </div>
      <h3 style={{ margin: '16px 0 8px' }}>Payments</h3>
      <TxnTable rows={txns.data?.filter((t: any) => t.merchantId === m.merchantId).slice(0, 10)} />
    </Modal>
  );
}

function Closures() {
  const list = useLoad(() => get(`${S.auth}/admin/account-closures`), []);
  const a = useAction();
  return (
    <><h1>Account closure requests</h1><Err msg={a.error} /><Ok msg={a.done} />
      <Card><Table rows={list.data} empty="No requests" cols={[{ h: 'User', r: (u: any) => <>{u.name}<div className="muted">{u.email}</div></> }, { h: 'Merchant', r: (u: any) => u.merchantId },
        { h: 'Reason', r: (u: any) => u.closureReason }, { h: '', r: (u: any) => <div className="row">
          <button className="btn danger sm" onClick={() => a.run(async () => { await post(`${S.auth}/admin/account-closures/${u.id}/approve`); list.reload(); }, 'Closed')}>Approve closure</button>
          <button className="btn ghost sm" onClick={() => a.run(async () => { await post(`${S.auth}/admin/account-closures/${u.id}/reject`); list.reload(); }, 'Kept open')}>Keep open</button></div> }]} /></Card></>
  );
}

function Users() {
  const list = useLoad(() => get(`${S.auth}/admin/users`), []);
  return (<><h1>Users</h1><Card><Table rows={list.data} cols={[{ h: 'Name', r: (u: any) => <>{u.name}<div className="muted">{u.email}</div></> },
    { h: 'Role', r: (u: any) => u.role }, { h: 'Merchant', r: (u: any) => u.merchantId || '—' }, { h: 'Team role', r: (u: any) => u.teamRole || '—' },
    { h: 'Status', r: (u: any) => <Badge v={u.status} /> }, { h: 'Last login', r: (u: any) => when(u.lastLoginAt) }]} /></Card></>);
}

function Transactions() {
  const [q, setQ] = useState('');
  const [status, setStatus] = useState('');
  const [open, setOpen] = useState<any>(null);
  const list = useLoad(() => get(`${S.pay}/admin/transactions?q=${encodeURIComponent(q)}&status=${status}`), [q, status]);
  const [raise, setRaise] = useState<any>(null);
  return (
    <>
      <h1>All transactions</h1>
      <Card>
        <div className="row" style={{ marginBottom: 12 }}><input placeholder="Search reference, email, name" value={q} onChange={(e) => setQ(e.target.value)} style={{ maxWidth: 320 }} />
          <select value={status} onChange={(e) => setStatus(e.target.value)} style={{ maxWidth: 200 }}><option value="">All statuses</option>
            {['SUCCESSFUL', 'FAILED', 'PENDING', 'ABANDONED', 'REFUNDED'].map((s) => <option key={s}>{s}</option>)}</select></div>
        <TxnTable rows={list.data} onRow={setOpen} admin />
      </Card>
      {open && <><TxnDetail t={open} onClose={() => setOpen(null)} onChange={list.reload} />
        {['SUCCESSFUL', 'PARTIALLY_REFUNDED'].includes(open.status) && <div style={{ position: 'fixed', bottom: 24, right: 24, zIndex: 60 }}>
          <button className="btn danger" onClick={() => { setRaise(open); setOpen(null); }}>Open a dispute on this payment</button></div>}</>}
      {raise && <RaiseDispute t={raise} onClose={() => setRaise(null)} />}
    </>
  );
}

function RaiseDispute({ t, onClose }: { t: any; onClose: () => void }) {
  const [f, setF] = useState({ reason: '', category: 'CHARGEBACK' });
  const a = useAction();
  return (<Modal title={`Dispute on ${t.reference}`} onClose={onClose}><Err msg={a.error} /><Ok msg={a.done} />
    <Field label="Category"><select value={f.category} onChange={(e) => setF({ ...f, category: e.target.value })}>{['CHARGEBACK', 'NOT_RECEIVED', 'FRAUD', 'DUPLICATE', 'OTHER'].map((c) => <option key={c}>{c}</option>)}</select></Field>
    <Field label="Reason"><textarea rows={3} value={f.reason} onChange={(e) => setF({ ...f, reason: e.target.value })} /></Field>
    <button className="btn" onClick={() => a.run(() => post(`${S.dispute}/admin/disputes`, { ...f, transactionRef: t.reference }), 'Dispute opened, merchant notified')}>Open dispute</button></Modal>);
}

function Settlements() {
  const list = useLoad(() => get(`${S.settle}/admin/settlements`), []);
  const q = useLoad(() => get(`${S.va}/admin/payout-queue`), []);
  const wallets = useLoad(() => get(`${S.va}/admin/wallets`), []);
  const a = useAction();
  const [res, setRes] = useState<any>(null);
  const queued = (q.data || []).filter((x: any) => x.status === 'QUEUED');
  return (
    <>
      <div className="spread"><h1>Settlements & T+1 batch</h1>
        <button className="btn" disabled={a.busy} onClick={() => a.run(async () => { setRes(await post(`${S.va}/admin/payout-queue/run-t1-batch`)); q.reload(); list.reload(); wallets.reload(); })}>Run T+1 batch now</button></div>
      <Err msg={a.error} />
      {res && <div className="alert ok">Batch {res.batchId}: {res.results.map((r: any) => `${r.merchantId} ${r.result}${r.paid ? ' ' + naira(r.paid) : ''}`).join(' · ') || 'nothing queued'}</div>}
      <div className="hint">The batch runs by itself every night at 1:00am Lagos time. The button runs it now for the demo.</div>
      <Card title={`Waiting for T+1 (${queued.length})`}><Table rows={queued} empty="Queue is empty" cols={[{ h: 'Merchant', r: (x: any) => x.merchantId },
        { h: 'Settlement', r: (x: any) => <span className="mono">{x.settlementRef}</span> }, { h: 'Amount', cls: 'r', r: (x: any) => naira(x.amount) }, { h: 'Note', r: (x: any) => x.note }, { h: 'Queued', r: (x: any) => when(x.createdAt) }]} /></Card>
      <Card title="All settlements"><Table rows={list.data} cols={[{ h: 'Merchant', r: (s: any) => s.businessName }, { h: 'Payment', r: (s: any) => <span className="mono">{s.transactionRef}</span> },
        { h: 'Amount', cls: 'r', r: (s: any) => naira(s.amount) }, { h: 'Fee', cls: 'r', r: (s: any) => naira(s.fee) }, { h: 'Referral', cls: 'r', r: (s: any) => naira(s.referralCommission) },
        { h: 'Net', cls: 'r', r: (s: any) => naira(s.netAmount) }, { h: 'Speed', r: (s: any) => <Badge v={s.payoutType} /> }, { h: 'Status', r: (s: any) => <Badge v={s.status} /> }, { h: 'Settled', r: (s: any) => when(s.settledAt) }]} /></Card>
      <Card title="Merchant wallets"><Table rows={wallets.data} cols={[{ h: 'Merchant', r: (w: any) => `${w.businessName} (${w.merchantId})` }, { h: 'Wallet', r: (w: any) => w.type },
        { h: 'Account', r: (w: any) => w.accountNumber }, { h: 'Balance', cls: 'r', r: (w: any) => naira(w.balance) }]} /></Card>
    </>
  );
}

function Payouts() {
  const list = useLoad(() => get(`${S.payout}/admin/payouts`), []);
  const a = useAction();
  return (<><h1>Payouts</h1><Err msg={a.error} /><Ok msg={a.done} />
    <Card><Table rows={list.data} cols={[{ h: 'Ref', r: (p: any) => <span className="mono">{p.payoutRef}</span> }, { h: 'Merchant', r: (p: any) => p.merchantId }, { h: 'Type', r: (p: any) => p.type.replace(/_/g, ' ') },
      { h: 'To', r: (p: any) => <>{p.accountName}<div className="muted">{p.bankName} {p.accountNumber}</div></> }, { h: 'Amount', cls: 'r', r: (p: any) => naira(p.amount) },
      { h: 'Status', r: (p: any) => <Badge v={p.status} /> }, { h: 'Date', r: (p: any) => when(p.createdAt) },
      { h: '', r: (p: any) => p.status === 'HELD_FOR_REVIEW' && <div className="row">
        <button className="btn green sm" onClick={() => a.run(async () => { await post(`${S.payout}/admin/payouts/${p.payoutRef}/approve`); list.reload(); }, 'Released')}>Release</button>
        <button className="btn danger sm" onClick={() => a.run(async () => { await post(`${S.payout}/admin/payouts/${p.payoutRef}/reject`, { note: 'Compliance' }); list.reload(); }, 'Rejected and refunded to wallet')}>Reject</button></div> }]} /></Card></>);
}

function Pricing() {
  const list = useLoad(() => get(`${S.settle}/admin/pricing`), []);
  const def = list.data?.find((p: any) => p.scope === 'DEFAULT');
  const [f, setF] = useState<any>(null);
  const a = useAction();
  const v = f || (def ? { feePercent: def.feePercent, feeCap: def.feeCap ? def.feeCap / 100 : '', referralPercent: def.referralPercent } : null);
  return (<><h1>Pricing</h1>
    {v && <Card title="Default pricing (all merchants)"><Err msg={a.error} /><Ok msg={a.done} />
      <div className="grid g3"><Field label="Fee %"><input value={v.feePercent} onChange={(e) => setF({ ...v, feePercent: e.target.value })} /></Field>
        <Field label="Fee cap (₦, optional)"><input value={v.feeCap} onChange={(e) => setF({ ...v, feeCap: e.target.value })} /></Field>
        <Field label="Referral commission %"><input value={v.referralPercent} onChange={(e) => setF({ ...v, referralPercent: e.target.value })} /></Field></div>
      <button className="btn" onClick={() => a.run(async () => { await put(`${S.settle}/admin/pricing`, { ...v, feeCap: v.feeCap ? Math.round(parseFloat(v.feeCap) * 100) : 0 }); setF(null); list.reload(); }, 'Saved')}>Save</button></Card>}
    <Card title="All pricing rules"><Table rows={list.data} cols={[{ h: 'Scope', r: (p: any) => p.scope }, { h: 'Fee', r: (p: any) => `${p.feePercent}%` }, { h: 'Cap', r: (p: any) => p.feeCap ? naira(p.feeCap) : 'None' },
      { h: 'Referral', r: (p: any) => `${p.referralPercent}%` }, { h: 'Updated', r: (p: any) => `${when(p.updatedAt)} by ${p.updatedBy}` }]} /></Card></>);
}

function Disputes() {
  const list = useLoad(() => get(`${S.dispute}/admin/disputes`), []);
  const [open, setOpen] = useState<any>(null);
  const [note, setNote] = useState('');
  const a = useAction();
  return (<><h1>Disputes</h1><div className="hint">To open a dispute, go to Transactions, pick a payment and click "Open a dispute".</div>
    <Card><Table rows={list.data} onRow={(d: any) => get(`${S.dispute}/admin/disputes/${d.disputeRef}`).then(setOpen)} empty="No disputes" cols={[
      { h: 'Dispute', r: (d: any) => <span className="mono">{d.disputeRef}</span> }, { h: 'Merchant', r: (d: any) => d.businessName }, { h: 'Payment', r: (d: any) => <span className="mono">{d.transactionRef}</span> },
      { h: 'Amount', r: (d: any) => naira(d.amount) }, { h: 'Raised by', r: (d: any) => d.raisedBy }, { h: 'Status', r: (d: any) => <Badge v={d.status} /> }, { h: 'Opened', r: (d: any) => when(d.createdAt) }]} /></Card>
    {open && <Modal title={`Dispute ${open.disputeRef}`} onClose={() => setOpen(null)} wide><Err msg={a.error} /><Ok msg={a.done} />
      <KV rows={[['Merchant', open.businessName], ['Payment', open.transactionRef], ['Amount', naira(open.amount)], ['Customer', open.customerEmail], ['Category', open.category],
        ['Customer says', open.reason], ['Merchant says', open.merchantResponse], ['Status', <Badge v={open.status} />], ['Decision', open.resolutionNote], ['Decided by', open.resolvedBy]]} />
      <h3 style={{ margin: '14px 0 8px' }}>Merchant evidence</h3><EvidenceList items={open.evidence} />
      {!open.status.startsWith('RESOLVED') && <div style={{ marginTop: 14 }}><Field label="Decision note"><input value={note} onChange={(e) => setNote(e.target.value)} /></Field>
        <div className="row"><button className="btn green" onClick={() => a.run(async () => { setOpen(await post(`${S.dispute}/admin/disputes/${open.disputeRef}/resolve`, { winner: 'MERCHANT', note })); list.reload(); }, 'Merchant wins')}>Merchant wins</button>
          <button className="btn danger" onClick={() => a.run(async () => { setOpen(await post(`${S.dispute}/admin/disputes/${open.disputeRef}/resolve`, { winner: 'CUSTOMER', note })); list.reload(); }, 'Customer wins, refund started')}>Customer wins (refund)</button></div></div>}
    </Modal>}</>);
}

function Tickets() {
  const list = useLoad(() => get(`${S.dispute}/admin/support/tickets`), []);
  const [open, setOpen] = useState<any>(null);
  const [msg, setMsg] = useState('');
  return (<><h1>Support tickets</h1><Card><Table rows={list.data} onRow={setOpen} empty="No tickets" cols={[{ h: 'Ticket', r: (t: any) => <span className="mono">{t.ticketRef}</span> },
    { h: 'Merchant', r: (t: any) => t.merchantId }, { h: 'Topic', r: (t: any) => t.category }, { h: 'Subject', r: (t: any) => t.subject }, { h: 'Status', r: (t: any) => <Badge v={t.status} /> }, { h: 'Updated', r: (t: any) => when(t.updatedAt) }]} /></Card>
    {open && <Modal title={`${open.ticketRef} · ${open.subject}`} onClose={() => setOpen(null)}>{open.thread.map((m: any, i: number) => <div key={i} className="notif"><b>{m.by}</b> <span className="muted">{when(m.at)}</span><div>{m.message}</div></div>)}
      <Field label="Reply"><textarea rows={2} value={msg} onChange={(e) => setMsg(e.target.value)} /></Field>
      <div className="row"><button className="btn" onClick={() => post(`${S.dispute}/support/tickets/${open.ticketRef}/reply`, { message: msg }).then((t) => { setOpen(t); setMsg(''); list.reload(); })}>Reply</button>
        <button className="btn ghost" onClick={() => post(`${S.dispute}/support/tickets/${open.ticketRef}/reply`, { message: '', status: 'CLOSED' }).then((t) => { setOpen(t); list.reload(); })}>Close ticket</button></div></Modal>}</>);
}

function Notifications() {
  const [to, setTo] = useState('');
  const list = useLoad(() => get(`${S.notify}/admin/notifications?to=${encodeURIComponent(to)}`), [to]);
  return (<><h1>Notifications sent</h1><div className="hint">Every email, SMS and in-app message from every service goes through notification-service. On this demo the providers are in sandbox mode, so messages are stored here instead of being delivered. Login codes show up here.</div>
    <Card><input placeholder="Filter by recipient email/phone" value={to} onChange={(e) => setTo(e.target.value)} style={{ maxWidth: 320, marginBottom: 12 }} />
      <Table rows={list.data} cols={[{ h: 'When', r: (m: any) => when(m.createdAt) }, { h: 'Channel', r: (m: any) => m.channel }, { h: 'To', r: (m: any) => m.to },
        { h: 'Template', r: (m: any) => <span className="mono">{m.template}</span> }, { h: 'Message', r: (m: any) => <><b>{m.subject}</b><div className="muted">{m.body}</div></> }, { h: 'Provider', r: (m: any) => <span className="muted">{m.provider}</span> }]} /></Card></>);
}

function Activity() {
  const [mid, setMid] = useState('');
  const list = useLoad(() => get(`${S.audit}/admin/activity-logs?merchantId=${mid}`), [mid]);
  return (<><h1>Activity log (all services)</h1><Card><input placeholder="Filter by merchant ID e.g. MER-100001" value={mid} onChange={(e) => setMid(e.target.value)} style={{ maxWidth: 320, marginBottom: 12 }} />
    <Table rows={list.data} cols={[{ h: 'When', r: (l: any) => when(l.createdAt) }, { h: 'Merchant', r: (l: any) => l.merchantId || '—' }, { h: 'Who', r: (l: any) => l.actorEmail },
      { h: 'Action', r: (l: any) => <b>{l.action.replace(/_/g, ' ')}</b> }, { h: 'Details', r: (l: any) => l.details }, { h: 'Service', r: (l: any) => <span className="muted">{l.sourceService}</span> }]} /></Card></>);
}

function SystemPage() {
  const h = useLoad(() => get('/system/health'), []);
  const ev = useLoad(() => get('/system/events'), []);
  return (<>
    <div className="spread"><h1>Services & events</h1><button className="btn ghost" onClick={() => { h.reload(); ev.reload(); }}>Refresh</button></div>
    <Card title={`Microservices ${h.data ? `(${h.data.up}/${h.data.total} up)` : ''}`}><Table rows={h.data?.services} cols={[{ h: 'Service', r: (s: any) => <b>{s.service}</b> },
      { h: 'Status', r: (s: any) => <Badge v={s.status} /> }, { h: 'Database', r: (s: any) => <Badge v={s.db} /> }, { h: 'Latency', r: (s: any) => s.latencyMs != null ? `${s.latencyMs} ms` : '—' },
      { h: 'Running since', r: (s: any) => when(s.startedAt) }, { h: 'Error', r: (s: any) => <span className="muted">{s.error}</span> }]} /></Card>
    <Card title="Event topics (who listens)"><Table rows={ev.data ? Object.entries(ev.data.topics) : null} cols={[{ h: 'Topic', r: (t: any) => <span className="mono">{t[0]}</span> },
      { h: 'Consumers', r: (t: any) => t[1].join(', ') }]} /></Card>
    <Card title="Event stream (latest)"><Table rows={ev.data?.events} cols={[{ h: 'When', r: (e: any) => when(e.createdAt) }, { h: 'Publisher', r: (e: any) => e.publisher },
      { h: 'Topic', r: (e: any) => <span className="mono">{e.topic}</span> }, { h: 'Event', r: (e: any) => e.type }, { h: 'Delivery', r: (e: any) => <Badge v={e.status} /> },
      { h: 'Tries', r: (e: any) => e.attempts }, { h: 'Error', r: (e: any) => <span className="muted">{e.error}</span> }]} /></Card>
  </>);
}
