import { useEffect, useState } from 'react';
import { NavLink, Navigate, Route, Routes } from 'react-router-dom';
import { download, get, post, S } from '../api';
import { useAuth } from '../auth';
import { Badge, Bars, Card, Err, Field, KV, Modal, Ok, Stat, Table, naira, toKobo, useAction, useLoad, when, day } from '../ui';
import { ApiKeys, ActivityLog, Customers, Disputes, Invoices, Links, Notifications, Referral, Settings, Subscriptions, Support, Team } from './MerchantMore';

export function useMode() {
  const [mode, setM] = useState(localStorage.getItem('qp_mode') || 'LIVE');
  useEffect(() => {
    const f = () => setM(localStorage.getItem('qp_mode') || 'LIVE');
    window.addEventListener('qp-mode', f);
    return () => window.removeEventListener('qp-mode', f);
  }, []);
  return mode;
}

function setMode(m: string) {
  localStorage.setItem('qp_mode', m);
  window.dispatchEvent(new Event('qp-mode'));
}

const NAV: [string, string, string?][] = [
  ['', 'Overview'],
  ['#', 'Payments'],
  ['transactions', 'Transactions'], ['links', 'Payment links'], ['subscriptions', 'Plans & subscriptions'], ['customers', 'Customers'], ['invoices', 'Invoices'],
  ['#', 'Money'],
  ['settlements', 'Settlements'], ['wallet', 'Wallet & payouts'], ['disputes', 'Disputes'], ['referral', 'Referral earnings'],
  ['#', 'Developers'],
  ['developers', 'API keys & webhooks'],
  ['#', 'Account'],
  ['notifications', 'Notifications'], ['activity', 'Activity log'], ['team', 'Team'], ['settings', 'Settings'], ['support', 'Support'],
];

export function MerchantApp() {
  const { user, signOut } = useAuth();
  const mode = useMode();
  const profile = useLoad(() => get(`${S.identity}/merchant/profile`), []);
  const notes = useLoad(() => get(`${S.notify}/notifications`), []);
  const p = profile.data;
  return (
    <div className="shell">
      <aside className="side">
        <div className="brand"><img src="/mark.svg" />QuickPay</div>
        {NAV.map(([to, label], i) => to === '#'
          ? <div key={i} className="sec">{label}</div>
          : <NavLink key={to} to={`/m/${to}`} end={to === ''}>{label}{to === 'notifications' && notes.data?.unread ? ` (${notes.data.unread})` : ''}</NavLink>)}
      </aside>
      <div className="main">
        <div className="top">
          <div>
            <b>{p?.businessName || '…'}</b> <span className="muted mono">{user?.merchantId}</span>{' '}
            {p && <Badge v={p.kycStatus === 'APPROVED' ? 'LIVE' : 'TEST'} />}
          </div>
          <div className="row">
            <div className="toggle">
              {['TEST', 'LIVE'].map((m) => <button key={m} className={mode === m ? 'on' : ''} onClick={() => setMode(m)}>{m === 'TEST' ? 'Test' : 'Live'}</button>)}
            </div>
            <span className="muted">{user?.name} · {user?.teamRole}</span>
            <button className="btn ghost sm" onClick={signOut}>Sign out</button>
          </div>
        </div>
        <div className="content">
          {p && p.kycStatus !== 'APPROVED' && (
            <div className="alert info">
              {p.kycStatus === 'PENDING' ? 'Your KYC is under review. You can keep testing meanwhile.' :
                p.kycStatus === 'REJECTED' ? `KYC was rejected: ${p.kycNote}. Update it in Settings → KYC.` :
                  'You are in test mode. Complete KYC in Settings to accept live payments.'}{' '}
              <NavLink to="/m/settings">Go to KYC</NavLink>
            </div>
          )}
          <Routes>
            <Route index element={<Overview />} />
            <Route path="transactions" element={<Transactions />} />
            <Route path="settlements" element={<Settlements />} />
            <Route path="wallet" element={<Wallet />} />
            <Route path="links" element={<Links />} />
            <Route path="subscriptions" element={<Subscriptions />} />
            <Route path="customers" element={<Customers />} />
            <Route path="invoices" element={<Invoices />} />
            <Route path="disputes" element={<Disputes />} />
            <Route path="referral" element={<Referral />} />
            <Route path="developers" element={<ApiKeys />} />
            <Route path="notifications" element={<Notifications onRead={notes.reload} />} />
            <Route path="activity" element={<ActivityLog />} />
            <Route path="team" element={<Team />} />
            <Route path="settings" element={<Settings onChange={profile.reload} />} />
            <Route path="support" element={<Support />} />
            <Route path="*" element={<Navigate to="/m" replace />} />
          </Routes>
        </div>
      </div>
    </div>
  );
}

function Overview() {
  const mode = useMode();
  const stats = useLoad(() => get(`${S.pay}/transactions/stats?mode=${mode}`), [mode]);
  const sum = useLoad(() => get(`${S.settle}/settlements/summary`), []);
  const wallet = useLoad(() => get(`${S.va}/wallets`), []);
  const recent = useLoad(() => get(`${S.pay}/transactions?mode=${mode}`), [mode]);
  const s = stats.data;
  const last = sum.data?.lastSettlement;
  return (
    <>
      <div className="spread"><h1>Overview</h1><span className="muted">{mode === 'TEST' ? 'Showing test data' : 'Showing live data'}</span></div>
      <Err msg={stats.error} />
      <div className="grid g4">
        <Stat label="Total collected" value={naira(s?.totalVolume)} sub={`${s?.successfulCount ?? 0} successful payments`} />
        <Stat label="Success rate" value={`${s?.successRate ?? 0}%`} sub={`${s?.failedCount ?? 0} failed · ${s?.abandonedCount ?? 0} abandoned`} />
        <Stat label="Collection wallet" value={naira(wallet.data?.collection?.balance)} sub={wallet.data?.collection ? `QuickPay MFB ${wallet.data.collection.accountNumber}` : ''} />
        <Stat label="Last settlement" value={last ? naira(last.netAmount) : '—'} sub={last ? `${when(last.settledAt)} · ${last.destination || ''}` : 'No settlement yet'} />
      </div>
      <div className="grid g3">
        <Stat label="Waiting to settle" value={naira(sum.data?.pendingSettlement)} sub={`Next T+1 batch ${when(sum.data?.nextBatchAt)}`} />
        <Stat label="Total settled" value={naira(sum.data?.totalSettled)} sub={`Fees paid ${naira(sum.data?.totalFees)} (${sum.data?.feePercent ?? '1.5'}%)`} />
        <Stat label="Refunded" value={naira(s?.refunded)} sub="Taken from your wallet" />
      </div>
      <div className="grid g2">
        <Card title="Last 14 days">{s ? <Bars data={s.daily} /> : null}</Card>
        <Card title="By payment method">
          <Table rows={s ? Object.entries(s.byChannel) : null} empty="No payments yet" cols={[
            { h: 'Method', r: (r: any) => r[0] }, { h: 'Amount', cls: 'r', r: (r: any) => naira(r[1]) }]} />
        </Card>
      </div>
      <Card title="Recent payments">
        <TxnTable rows={recent.data?.slice(0, 8)} />
      </Card>
    </>
  );
}

export function TxnTable({ rows, onRow, admin }: { rows: any[] | undefined | null; onRow?: (r: any) => void; admin?: boolean }) {
  return (
    <Table rows={rows} onRow={onRow} empty="No transactions yet. Share a payment link to get paid." cols={[
      { h: 'Reference', r: (t) => <span className="mono">{t.reference}</span> },
      ...(admin ? [{ h: 'Merchant', r: (t: any) => t.businessName }] : []),
      { h: 'Customer', r: (t) => <>{t.customerName || '—'}<div className="muted">{t.customerEmail}</div></> },
      { h: 'Method', r: (t) => t.channel ? <>{t.channel}{t.cardLast4 ? <span className="muted"> ****{t.cardLast4}</span> : null}</> : '—' },
      { h: 'Amount', cls: 'r', r: (t) => naira(t.amount) },
      { h: 'Status', r: (t) => <Badge v={t.status} /> },
      { h: 'Settlement', r: (t) => <><Badge v={t.settlementStatus} />{t.settlementDate && <div className="muted">{when(t.settlementDate)}</div>}</> },
      { h: 'Date', r: (t) => when(t.createdAt) },
    ]} />
  );
}

export function TxnDetail({ t, onClose, onChange, canRefund = true }: { t: any; onClose: () => void; onChange: () => void; canRefund?: boolean }) {
  const [amt, setAmt] = useState('');
  const [reason, setReason] = useState('');
  const a = useAction();
  const refundable = ['SUCCESSFUL', 'PARTIALLY_REFUNDED'].includes(t.status);
  return (
    <Modal title={`Payment ${t.reference}`} onClose={onClose} wide>
      <div className="row" style={{ marginBottom: 12 }}><Badge v={t.status} /><Badge v={t.mode} /><Badge v={t.settlementStatus} /></div>
      <KV rows={[
        ['Amount', naira(t.amount)], ['Fee', naira(t.fee)], ['You get', naira(t.netAmount)], ['Refunded', naira(t.refundedAmount)],
        ['Customer', `${t.customerName || ''} ${t.customerEmail}`], ['Method', `${t.channel || '—'} ${t.cardBrand || ''} ${t.cardLast4 ? '****' + t.cardLast4 : ''}`],
        ['Source', t.source], ['Link / invoice', t.linkCode || t.invoiceRef || t.subscriptionId || t.merchantReference || '—'],
        ['Paid at', when(t.paidAt)], ['Settlement ref', t.settlementReferenceId], ['Settled at', when(t.settlementDate)], ['Failure', t.failureReason],
      ]} />
      <h3 style={{ margin: '18px 0 8px' }}>What happened</h3>
      <div className="flow">
        <span className="step">payment-gateway: {t.status}</span>→
        <span className="step">quickpay.settlement event</span>→
        <span className="step">settlement-service: fee {naira(t.fee)}</span>→
        <span className="step">virtual-account: wallet credit</span>→
        <span className="step">payout: {t.settlementStatus === 'SETTLED' ? 'paid to bank' : 'waiting'}</span>→
        <span className="step">payment.gateway event: {t.settlementStatus}</span>
      </div>
      {canRefund && refundable && (
        <>
          <h3 style={{ margin: '18px 0 8px' }}>Refund</h3>
          <Err msg={a.error} /><Ok msg={a.done} />
          <div className="grid g3">
            <Field label="Amount (₦)" hint="Leave empty for full refund"><input value={amt} onChange={(e) => setAmt(e.target.value)} /></Field>
            <Field label="Reason"><input value={reason} onChange={(e) => setReason(e.target.value)} /></Field>
            <div style={{ paddingTop: 22 }}>
              <button className="btn danger" disabled={a.busy} onClick={() => a.run(async () => {
                await post(`${S.pay}/transactions/${t.reference}/refund`, { amount: amt ? toKobo(amt) : 0, reason });
                onChange();
              }, 'Refund done')}>Refund</button>
            </div>
          </div>
        </>
      )}
    </Modal>
  );
}

function Transactions() {
  const mode = useMode();
  const [status, setStatus] = useState('');
  const [q, setQ] = useState('');
  const [open, setOpen] = useState<any>(null);
  const list = useLoad(() => get(`${S.pay}/transactions?mode=${mode}&status=${status}&q=${encodeURIComponent(q)}`), [mode, status, q]);
  return (
    <>
      <div className="spread"><h1>Transactions</h1>
        <button className="btn ghost" onClick={() => download(`${S.audit}/reports/transactions.csv`, 'quickpay-transactions.csv')}>Export CSV</button></div>
      <Card>
        <div className="row" style={{ marginBottom: 12 }}>
          <input placeholder="Search reference, email or name" value={q} onChange={(e) => setQ(e.target.value)} style={{ maxWidth: 320 }} />
          <select value={status} onChange={(e) => setStatus(e.target.value)} style={{ maxWidth: 200 }}>
            <option value="">All statuses</option>
            {['SUCCESSFUL', 'FAILED', 'PENDING', 'ABANDONED', 'REFUNDED', 'PARTIALLY_REFUNDED'].map((s) => <option key={s}>{s}</option>)}
          </select>
        </div>
        <Err msg={list.error} />
        <TxnTable rows={list.data} onRow={setOpen} />
      </Card>
      {open && <TxnDetail t={open} onClose={() => setOpen(null)} onChange={() => { list.reload(); }} />}
    </>
  );
}

function Settlements() {
  const list = useLoad(() => get(`${S.settle}/settlements`), []);
  const sum = useLoad(() => get(`${S.settle}/settlements/summary`), []);
  const accts = useLoad(() => get(`${S.identity}/merchant/settlement-accounts`), []);
  const primary = accts.data?.find((a: any) => a.primary);
  return (
    <>
      <h1>Settlements</h1>
      <div className="grid g4">
        <Stat label="Total settled" value={naira(sum.data?.totalSettled)} />
        <Stat label="Waiting to settle" value={naira(sum.data?.pendingSettlement)} />
        <Stat label="Fees" value={naira(sum.data?.totalFees)} sub={`${sum.data?.feePercent ?? '1.5'}% per payment${sum.data?.feeCap ? `, capped at ${naira(sum.data.feeCap)}` : ''}`} />
        <Stat label="Settles to" value={primary ? primary.settlementSpeed : '—'} sub={primary ? `${primary.bankName} ${primary.accountNumber}` : 'Add an account in Settings'} />
      </div>
      <div className="hint">Accounts at <b>QuickPay MFB</b> are paid <b>instantly</b> after each payment. Other banks are paid in the <b>T+1 batch at 1:00am</b> (Lagos time).</div>
      <Card title="Settlement history">
        <Table rows={list.data} empty="No settlements yet" cols={[
          { h: 'Settlement', r: (s: any) => <span className="mono">{s.settlementRef}</span> },
          { h: 'Payment', r: (s: any) => <span className="mono">{s.transactionRef}</span> },
          { h: 'Amount', cls: 'r', r: (s: any) => naira(s.amount) },
          { h: 'Fee', cls: 'r', r: (s: any) => naira(s.fee) },
          { h: 'Net', cls: 'r', r: (s: any) => <b>{naira(s.netAmount)}</b> },
          { h: 'Speed', r: (s: any) => <Badge v={s.payoutType} /> },
          { h: 'Status', r: (s: any) => <Badge v={s.status} /> },
          { h: 'Paid to', r: (s: any) => s.destination || '—' },
          { h: 'Settled at', r: (s: any) => when(s.settledAt) },
        ]} />
      </Card>
    </>
  );
}

function Wallet() {
  const w = useLoad(() => get(`${S.va}/wallets`), []);
  const entries = useLoad(() => get(`${S.va}/wallets/entries`), []);
  const payouts = useLoad(() => get(`${S.payout}/payouts`), []);
  const pin = useLoad(() => get(`${S.payout}/payouts/pin`), []);
  const [show, setShow] = useState<null | 'single' | 'bulk'>(null);
  const reload = () => { w.reload(); entries.reload(); payouts.reload(); };
  const c = w.data?.collection, r = w.data?.referral;
  return (
    <>
      <div className="spread"><h1>Wallet & payouts</h1>
        <div className="row">
          <button className="btn" onClick={() => setShow('single')}>Send money</button>
          <button className="btn ghost" onClick={() => setShow('bulk')}>Bulk transfer</button>
        </div>
      </div>
      {pin.data && !pin.data.hasPin && <div className="alert info">Set a 4-digit transaction PIN in Settings → Security before sending money.</div>}
      <div className="grid g3">
        <Stat label="Collection wallet" value={naira(c?.balance)} sub={c ? `${c.bankName} · ${c.accountNumber} · ${c.accountName}` : ''} />
        <Stat label="Referral wallet" value={naira(r?.balance)} sub={r ? `${r.bankName} · ${r.accountNumber}` : ''} />
        <Stat label="Queued for T+1" value={naira(w.data?.queuedForT1)} sub="Goes out in the 1:00am batch" />
      </div>
      <Card title="Payouts">
        <Table rows={payouts.data} empty="No payouts yet" cols={[
          { h: 'Ref', r: (p: any) => <span className="mono">{p.payoutRef}</span> },
          { h: 'Type', r: (p: any) => p.type.replace(/_/g, ' ') },
          { h: 'To', r: (p: any) => <>{p.accountName}<div className="muted">{p.bankName} {p.accountNumber}</div></> },
          { h: 'Amount', cls: 'r', r: (p: any) => naira(p.amount) },
          { h: 'Fee', cls: 'r', r: (p: any) => naira(p.fee) },
          { h: 'Status', r: (p: any) => <><Badge v={p.status} />{p.failureReason && <div className="muted">{p.failureReason}</div>}</> },
          { h: 'Date', r: (p: any) => when(p.createdAt) },
        ]} />
      </Card>
      <Card title="Wallet statement">
        <Table rows={entries.data} empty="No wallet movements yet" cols={[
          { h: 'Date', r: (e: any) => when(e.createdAt) },
          { h: 'Wallet', r: (e: any) => e.walletType },
          { h: 'What', r: (e: any) => <>{e.category.replace(/_/g, ' ')}<div className="muted">{e.narration}</div></> },
          { h: 'In', cls: 'r', r: (e: any) => e.direction === 'CREDIT' ? naira(e.amount) : '' },
          { h: 'Out', cls: 'r', r: (e: any) => e.direction === 'DEBIT' ? naira(e.amount) : '' },
          { h: 'Balance', cls: 'r', r: (e: any) => naira(e.balanceAfter) },
        ]} />
      </Card>
      {show === 'single' && <SendMoney onClose={() => setShow(null)} onDone={reload} />}
      {show === 'bulk' && <BulkSend onClose={() => setShow(null)} onDone={reload} />}
    </>
  );
}

function SendMoney({ onClose, onDone }: { onClose: () => void; onDone: () => void }) {
  const banks = useLoad(() => get(`${S.payout}/banks`), []);
  const [f, setF] = useState({ bankCode: '058', accountNumber: '', amount: '', narration: '', pin: '', sourceWallet: 'COLLECTION' });
  const [name, setName] = useState('');
  const a = useAction();
  const set = (k: string) => (e: any) => setF({ ...f, [k]: e.target.value });
  const lookup = () => a.run(async () => setName((await post(`${S.payout}/banks/name-enquiry`, { bankCode: f.bankCode, accountNumber: f.accountNumber })).accountName));
  return (
    <Modal title="Send money" onClose={onClose}>
      <Err msg={a.error} /><Ok msg={a.done} />
      <Field label="From"><select value={f.sourceWallet} onChange={set('sourceWallet')}><option value="COLLECTION">Collection wallet</option><option value="REFERRAL">Referral wallet</option></select></Field>
      <Field label="Bank"><select value={f.bankCode} onChange={set('bankCode')}>{banks.data?.map((b: any) => <option key={b.code} value={b.code}>{b.name}</option>)}</select></Field>
      <Field label="Account number" hint={name ? <b style={{ color: 'var(--green)' }}>{name}</b> : 'We check the name before you send'}>
        <div className="row"><input value={f.accountNumber} onChange={(e) => { setName(''); set('accountNumber')(e); }} maxLength={10} style={{ flex: 1 }} />
          <button className="btn ghost sm" onClick={lookup} disabled={f.accountNumber.length !== 10}>Check name</button></div>
      </Field>
      <Field label="Amount (₦)"><input value={f.amount} onChange={set('amount')} /></Field>
      <Field label="Narration"><input value={f.narration} onChange={set('narration')} /></Field>
      <Field label="Transaction PIN"><input type="password" maxLength={4} value={f.pin} onChange={set('pin')} /></Field>
      <button className="btn block" disabled={a.busy || !name} onClick={() => a.run(async () => {
        const r = await post(`${S.payout}/payouts/transfer`, { ...f, amount: toKobo(f.amount) });
        onDone();
        a.setDone(`${r.status.replace(/_/g, ' ')}: ${naira(r.amount)} to ${r.accountName}. Fee ${naira(r.fee)}.`);
      })}>Send</button>
      <p className="muted" style={{ fontSize: 12 }}>NIP fee: ₦10.75 up to ₦5,000 · ₦26.88 up to ₦50,000 · ₦53.75 above. Free to QuickPay MFB. Over ₦5m is held for review.</p>
    </Modal>
  );
}

function BulkSend({ onClose, onDone }: { onClose: () => void; onDone: () => void }) {
  const [csv, setCsv] = useState('058,0123456789,1500,Stock\n044,0690000031,2000,Rider');
  const [pin, setPin] = useState('');
  const [res, setRes] = useState<any>(null);
  const a = useAction();
  return (
    <Modal title="Bulk transfer" onClose={onClose} wide>
      <Err msg={a.error} />
      <Field label="One transfer per line: bankCode,accountNumber,amountNaira,narration"><textarea rows={6} value={csv} onChange={(e) => setCsv(e.target.value)} className="mono" /></Field>
      <Field label="Transaction PIN"><input type="password" maxLength={4} value={pin} onChange={(e) => setPin(e.target.value)} style={{ maxWidth: 160 }} /></Field>
      <button className="btn" disabled={a.busy} onClick={() => a.run(async () => {
        const items = csv.split('\n').map((l) => l.trim()).filter(Boolean).map((l) => {
          const [bankCode, accountNumber, amount, narration] = l.split(',').map((x) => x.trim());
          return { bankCode, accountNumber, amount: toKobo(amount), narration };
        });
        setRes(await post(`${S.payout}/payouts/bulk`, { items, pin }));
        onDone();
      })}>Send all</button>
      {res && <div style={{ marginTop: 14 }}><b>Batch {res.batchRef}</b>
        <Table rows={res.results} cols={[{ h: 'Account', r: (r: any) => `${r.accountName || ''} ${r.accountNumber}` }, { h: 'Amount', r: (r: any) => naira(r.amount) },
          { h: 'Status', r: (r: any) => <><Badge v={r.status} /> <span className="muted">{r.failureReason}</span></> }]} /></div>}
    </Modal>
  );
}

export { day };
