import { FormEvent, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { post, S } from '../api';
import { useAuth } from '../auth';
import { Err, Field, Ok, useAction } from '../ui';

function Shell({ children }: { children: React.ReactNode }) {
  return (
    <div className="auth-wrap">
      <div className="auth-art">
        <div className="row"><img src="/mark.svg" width={36} /><b style={{ fontSize: 20 }}>QuickPay</b></div>
        <div>
          <h1>Collect payments.<br />Get settled fast.</h1>
          <p style={{ opacity: .85, maxWidth: 420 }}>Payment links, invoices, subscriptions and an API for your website. Instant settlement to QuickPay MFB, next-day to any other bank.</p>
        </div>
        <small style={{ opacity: .6 }}>Demo build · 12 microservices · 1.5% per transaction</small>
      </div>
      <div className="auth-form">{children}</div>
    </div>
  );
}

function OtpStep({ email, purpose, onDone }: { email: string; purpose: 'LOGIN' | 'SIGNUP'; onDone: (r: any) => void }) {
  const [otp, setOtp] = useState('');
  const a = useAction();
  const submit = (e: FormEvent) => {
    e.preventDefault();
    a.run(async () => onDone(await post(`${S.auth}/auth/${purpose === 'SIGNUP' ? 'verify-email' : 'verify-otp'}`, { email, otp })));
  };
  return (
    <form onSubmit={submit}>
      <h2>Enter your code</h2>
      <p className="muted">We sent a 6-digit code to <b>{email}</b>.</p>
      <Err msg={a.error} />
      <Ok msg={a.done} />
      <Field label="6-digit code"><input value={otp} onChange={(e) => setOtp(e.target.value)} inputMode="numeric" maxLength={6} autoFocus /></Field>
      <button className="btn block" disabled={a.busy || otp.length < 6}>{a.busy ? 'Checking…' : 'Continue'}</button>
      <button type="button" className="btn ghost block" style={{ marginTop: 8 }}
        onClick={() => a.run(() => post(`${S.auth}/auth/resend-otp`, { email, purpose }), 'New code sent')}>Resend code</button>
      <p className="hint" style={{ marginTop: 12 }}>Demo: codes appear in Admin → Notifications. The demo login code is 246810.</p>
    </form>
  );
}

export function Login() {
  const [params] = useSearchParams();
  const isAdmin = params.get('admin') === '1';
  const [email, setEmail] = useState(isAdmin ? 'admin@quickpay.demo' : 'owner@adafoods.demo');
  const [password, setPassword] = useState('');
  const [step, setStep] = useState<null | 'LOGIN' | 'SIGNUP'>(null);
  const a = useAction();
  const { signIn } = useAuth();
  const nav = useNavigate();
  const done = (r: any) => {
    signIn(r.accessToken, r.user);
    nav(r.user.role === 'ADMIN' ? '/admin' : '/m');
  };
  const submit = (e: FormEvent) => {
    e.preventDefault();
    a.run(async () => {
      const r = await post(`${S.auth}/auth/login`, { email, password });
      setStep(r.purpose);
    });
  };
  return (
    <Shell>
      <div className="card">
        {step ? <OtpStep email={email} purpose={step} onDone={done} /> : (
          <form onSubmit={submit}>
            <h2>{isAdmin ? 'QuickPay admin sign in' : 'Sign in to your business'}</h2>
            <p className="muted">Password, then a code to your email (2-step).</p>
            <Err msg={a.error} />
            <Field label="Email"><input value={email} onChange={(e) => setEmail(e.target.value)} type="email" autoFocus /></Field>
            <Field label="Password"><input value={password} onChange={(e) => setPassword(e.target.value)} type="password" /></Field>
            <button className="btn block" disabled={a.busy}>{a.busy ? 'Signing in…' : 'Sign in'}</button>
            <div className="spread" style={{ marginTop: 14 }}>
              <Link to="/forgot">Forgot password?</Link>
              {!isAdmin && <Link to="/signup">Create a business account</Link>}
            </div>
          </form>
        )}
      </div>
    </Shell>
  );
}

export function Signup() {
  const [params] = useSearchParams();
  const [f, setF] = useState({ businessName: '', firstName: '', lastName: '', email: '', phone: '', password: '', referralCode: params.get('ref') || '' });
  const [sent, setSent] = useState(false);
  const a = useAction();
  const { signIn } = useAuth();
  const nav = useNavigate();
  const set = (k: string) => (e: any) => setF({ ...f, [k]: e.target.value });
  return (
    <Shell>
      <div className="card">
        {sent ? <OtpStep email={f.email} purpose="SIGNUP" onDone={(r) => { signIn(r.accessToken, r.user); nav('/m'); }} /> : (
          <form onSubmit={(e) => { e.preventDefault(); a.run(async () => { await post(`${S.auth}/auth/signup`, f); setSent(true); }); }}>
            <h2>Create your QuickPay account</h2>
            <p className="muted">Start in test mode at once. Go live after KYC.</p>
            <Err msg={a.error} />
            <Field label="Business name"><input value={f.businessName} onChange={set('businessName')} required /></Field>
            <div className="grid g2">
              <Field label="First name"><input value={f.firstName} onChange={set('firstName')} required /></Field>
              <Field label="Last name"><input value={f.lastName} onChange={set('lastName')} required /></Field>
            </div>
            <Field label="Work email"><input type="email" value={f.email} onChange={set('email')} required /></Field>
            <Field label="Phone"><input value={f.phone} onChange={set('phone')} required placeholder="080..." /></Field>
            <Field label="Password" hint="At least 8 characters"><input type="password" value={f.password} onChange={set('password')} required /></Field>
            <Field label="Referral code (optional)" hint="The business that referred you earns 0.2% of your live volume."><input value={f.referralCode} onChange={set('referralCode')} /></Field>
            <button className="btn block" disabled={a.busy}>{a.busy ? 'Creating…' : 'Create account'}</button>
            <p style={{ marginTop: 12 }}>Have an account? <Link to="/login">Sign in</Link></p>
          </form>
        )}
      </div>
    </Shell>
  );
}

export function Forgot() {
  const [email, setEmail] = useState('');
  const [otp, setOtp] = useState('');
  const [pw, setPw] = useState('');
  const [sent, setSent] = useState(false);
  const a = useAction();
  return (
    <Shell>
      <div className="card">
        <h2>Reset password</h2>
        <Err msg={a.error} />
        <Ok msg={a.done} />
        {!sent ? (
          <form onSubmit={(e) => { e.preventDefault(); a.run(async () => { await post(`${S.auth}/auth/forgot-password`, { email }); setSent(true); }); }}>
            <Field label="Email"><input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required /></Field>
            <button className="btn block" disabled={a.busy}>Send reset code</button>
          </form>
        ) : (
          <form onSubmit={(e) => { e.preventDefault(); a.run(() => post(`${S.auth}/auth/reset-password`, { email, otp, newPassword: pw }), 'Password changed. You can sign in now.'); }}>
            <Field label="Code from email"><input value={otp} onChange={(e) => setOtp(e.target.value)} /></Field>
            <Field label="New password"><input type="password" value={pw} onChange={(e) => setPw(e.target.value)} /></Field>
            <button className="btn block" disabled={a.busy}>Change password</button>
          </form>
        )}
        <p style={{ marginTop: 12 }}><Link to="/login">Back to sign in</Link></p>
      </div>
    </Shell>
  );
}

export function AcceptInvite() {
  const [params] = useSearchParams();
  const [pw, setPw] = useState('');
  const [first, setFirst] = useState('');
  const [last, setLast] = useState('');
  const a = useAction();
  const { signIn } = useAuth();
  const nav = useNavigate();
  return (
    <Shell>
      <div className="card">
        <h2>Join your team on QuickPay</h2>
        <p className="muted">Set your name and a password to accept the invite.</p>
        <Err msg={a.error} />
        <form onSubmit={(e) => { e.preventDefault(); a.run(async () => { const r = await post(`${S.auth}/auth/accept-invite`, { token: params.get('token'), password: pw, firstName: first, lastName: last }); signIn(r.accessToken, r.user); nav('/m'); }); }}>
          <div className="grid g2">
            <Field label="First name"><input value={first} onChange={(e) => setFirst(e.target.value)} /></Field>
            <Field label="Last name"><input value={last} onChange={(e) => setLast(e.target.value)} /></Field>
          </div>
          <Field label="Password"><input type="password" value={pw} onChange={(e) => setPw(e.target.value)} /></Field>
          <button className="btn block" disabled={a.busy}>Accept invite</button>
        </form>
      </div>
    </Shell>
  );
}
