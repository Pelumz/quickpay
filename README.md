# QuickPay

A standalone rebuild of the WayaQuick merchant payment gateway as a **new product**, keeping the same
microservice split.

## Services (`services/`)

| Service | WayaQuick equivalent | Job |
| --- | --- | --- |
| api-gateway | Kong / services.wayapay.ng | Routes `/{service}/**`, blocks `/internal/**`, public merchant API `/merchant-api/v1`, `/system/health`, `/system/events` |
| auth-service | WayaBank auth-service | Sign-up, email OTP, 2-step login, invites, password reset, account closure |
| identity-service | SPRING-IDENTITY-MANAGER | Merchant profile, KYC, settlement accounts, API keys, IP allowlist, webhooks, customers, plans, payment links, subscriptions, referral codes |
| payment-gateway-service | PAYMENTGATEWAY-SERVICE | Checkout (card / transfer / USSD / wallet), transactions, refunds, webhooks to merchants, recurring charges |
| settlement-service | WAYAPAY-SETTLEMENT-SERVICE | Fee (1.5% default), referral commission (0.2%), settlement records, pricing, revenue |
| virtual-account-service | 3.0 VIRTUAL-ACCOUNT-ACQUIRING | Collection + referral wallets, ledger, payout orchestrator: INSTANT (QuickPay MFB) vs T+1 batch 01:00 Lagos |
| payout-service | 3.0 PAYOUT_SERVICE | Banks, name enquiry, PIN, single + bulk transfers, NIP fees, review hold, settlement payouts |
| invoicing-service | WAYAQUICK-INVOICING-SYSTEM | Invoices with VAT/discount, send/remind, paid by checkout |
| dispute-service | PAYMENT-DISPUTE-RESOLUTION | Disputes with evidence, admin ruling, auto refund; support tickets |
| notification-service | NOTIFICATION-API-SERVICE | Every email / SMS / in-app message (sandbox providers on the demo) |
| role-access-service | ROLE-ACCESS-SERVICE | Team members, roles OWNER / ADMIN / DEVELOPER / VIEWER |
| audit-reporting-service | 3.0 AUDIT-AND-REPORTING | Activity log, admin dashboard, CSV reports |

Services call each other over HTTP with an internal token, and publish events through a transactional
outbox with retries. Kafka's topic names are kept: `quickpay.settlement`, `payment.gateway`, `notification`,
`quickpay.audit`, `invoice.events`, `merchant.events`, `dispute.events`.

## Frontend (`web/`)

One React app with three parts: the merchant dashboard (`/m`), the admin console (`/admin`) and the customer
checkout (`/pay/:link`, `/invoice/:ref`, `/checkout/:ref`).

## Run locally

```bash
./scripts/run-local.sh          # builds and starts all 12 services (H2 files in ./data)
cd web && npm install && npm run dev   # http://localhost:5180
python3 scripts/e2e.py          # 33 end-to-end checks through the gateway
./scripts/stop-local.sh
```

## Demo data

| What | Value |
| --- | --- |
| Admin | `admin@quickpay.demo` |
| Merchant (instant settlement, QuickPay MFB) | `owner@adafoods.demo` |
| Merchant (T+1 settlement, GTBank; referred by Ada) | `owner@bolustores.demo` |
| Password for all | `QuickPay123!` |
| Login OTP | `246810` |
| Test card | `5399 8300 0000 0008`, any future expiry, CVV `123`, OTP `123456` |
| Declined card | `4000 0000 0000 0002` |

## Deploy

`render.yaml` is a Render blueprint: 12 services, 1 Postgres with one schema per service, and 2 static sites.
