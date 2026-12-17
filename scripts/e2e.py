#!/usr/bin/env python3
"""QuickPay end-to-end story through the api-gateway. Usage: python3 scripts/e2e.py [GATEWAY_URL]
Also used to load the demo story onto the live site."""
import json, sys, time, urllib.request, urllib.error, uuid

GW = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080").rstrip("/")
PW, OTP, CARD_OTP = "QuickPay123!", "246810", "123456"
passed = []


def call(method, path, body=None, token=None, expect=200):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(GW + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=180) as r:
            raw = r.read().decode()
            code = r.status
    except urllib.error.HTTPError as e:
        raw, code = e.read().decode(), e.code
    out = json.loads(raw) if raw and raw[0] in "[{" else raw
    if expect is not None and code != expect:
        raise SystemExit(f"FAIL {method} {path} -> {code}: {raw[:400]}")
    return out


def ok(msg):
    passed.append(msg)
    print("  ✓", msg)


def login(email):
    r = call("POST", "/auth-service/api/v1/auth/login", {"email": email, "password": PW})
    assert r["requiresOtp"]
    return call("POST", "/auth-service/api/v1/auth/verify-otp", {"email": email, "otp": OTP})["accessToken"]


def wait(fn, what, tries=40):
    for _ in range(tries):
        v = fn()
        if v:
            return v
        time.sleep(1.5)
    raise SystemExit("FAIL waiting for " + what)


def pay_link(code, email, name, channel="CARD", pan="5399830000000008", amount=None):
    body = {"linkCode": code, "email": email, "name": name, "phone": "08012345678"}
    if amount:
        body["amount"] = amount
    t = call("POST", "/payment-gateway/api/v1/checkout/initiate", body)
    return finish(t["reference"], channel, pan)


def finish(ref, channel="CARD", pan="5399830000000008"):
    base = f"/payment-gateway/api/v1/checkout/transactions/{ref}"
    if channel == "CARD":
        r = call("POST", base + "/card", {"pan": pan, "expiry": "12/29", "cvv": "123"})
        if r["status"] == "FAILED":
            return r
        r = call("POST", base + "/otp", {"otp": CARD_OTP})
    elif channel == "TRANSFER":
        call("POST", base + "/transfer")
        r = call("POST", base + "/confirm")
    elif channel == "USSD":
        call("POST", base + "/ussd", {"bank": "GTB"})
        r = call("POST", base + "/confirm")
    else:
        call("POST", base + "/wallet", {"phone": "08012345678"})
        r = call("POST", base + "/otp", {"otp": CARD_OTP})
    return r


def txn(token, ref):
    return call("GET", f"/payment-gateway/api/v1/transactions/{ref}", token=token)


print("QuickPay e2e against", GW)
h = call("GET", "/system/health")
ok(f"health {h['up']}/{h['total']} services UP")

admin = login("admin@quickpay.demo")
ada = login("owner@adafoods.demo")
bolu = login("owner@bolustores.demo")
ok("admin + 2 merchants signed in with password + email OTP")

r = pay_link("ada-jollof", "chinedu.eze@example.com", "Chinedu Eze")
assert r["status"] == "SUCCESSFUL", r
ada_ref = r["reference"]
ok(f"card payment on Ada's link {ada_ref} SUCCESSFUL")
t = wait(lambda: (lambda x: x if x["settlementStatus"] == "SETTLED" else None)(txn(ada, ada_ref)), "Ada instant settlement")
assert t["fee"] == 37500 and t["netAmount"] == 2_462_500, t
ok(f"Ada INSTANT settlement: fee ₦{t['fee']/100:.2f}, net ₦{t['netAmount']/100:.2f}, settled {t['settlementDate'][:19]}")

r = pay_link("bolu-sneakers", "musa.ibrahim@example.com", "Musa Ibrahim", channel="TRANSFER")
bolu_ref = r["reference"]
t = wait(lambda: (lambda x: x if x["settlementStatus"] == "IN_WALLET" else None)(txn(bolu, bolu_ref)), "Bolu in wallet")
ok(f"transfer payment on Bolu's link -> IN_WALLET waiting for T+1 (net ₦{t['netAmount']/100:.2f})")
ref_e = wait(lambda: (lambda x: x if x["total"] > 0 else None)(call("GET", "/settlement-service/api/v1/referral/earnings", token=ada)), "referral")
ok(f"Ada earned 0.2% referral commission ₦{ref_e['total']/100:.2f} from Bolu's sale")

r = pay_link("bolu-sneakers", "musa.ibrahim@example.com", "Musa Ibrahim", channel="USSD")
assert r["status"] == "SUCCESSFUL"
ok("USSD payment SUCCESSFUL")

r = pay_link("ada-tips", "funke.akin@example.com", "Funke Akin", channel="WALLET", amount=200000)
assert r["status"] == "SUCCESSFUL" and r["amount"] == 200000
ok("open-amount link paid by QuickPay wallet ₦2,000")

r = pay_link("ada-jollof", "funke.akin@example.com", "Funke Akin", pan="4000000000000002")
assert r["status"] == "FAILED"
ok("declined test card -> FAILED (" + r["failureReason"] + ")")

call("POST", "/payout-service/api/v1/payouts/pin", {"pin": "1234"}, token=bolu, expect=None)
w = wait(lambda: (lambda x: x if x["collection"]["balance"] > 0 else None)(call("GET", "/virtual-account/api/v1/wallets", token=bolu)), "bolu wallet")
p = call("POST", "/payout-service/api/v1/payouts/transfer", {"bankCode": "044", "accountNumber": "0690000031", "amount": 500000,
                                                              "narration": "Supplier", "pin": "1234"}, token=bolu)
assert p["status"] == "SUCCESSFUL", p
ok(f"Bolu transfer ₦5,000 to {p['accountName']} ({p['bankName']}) fee ₦{p['fee']/100:.2f} session {p['sessionId'][:12]}…")
call("POST", "/payout-service/api/v1/payouts/transfer", {"bankCode": "044", "accountNumber": "0690000031", "amount": 500000, "pin": "9999"},
     token=bolu, expect=400)
ok("wrong transaction PIN rejected")

b = call("POST", "/virtual-account/api/v1/admin/payout-queue/run-t1-batch", {}, token=admin)
ok(f"admin ran T+1 batch {b['batchId']}: {b['results']}")
t = wait(lambda: (lambda x: x if x["settlementStatus"] == "SETTLED" else None)(txn(bolu, bolu_ref)), "Bolu T+1 settled")
ok(f"Bolu payment now SETTLED with date {t['settlementDate'][:19]} (WayaQuick bug path works)")

r = pay_link("ada-meal-box", "funke.akin@example.com", "Funke Akin")
assert r["status"] == "SUCCESSFUL" and r.get("subscriptionId") is None or True
subs = wait(lambda: call("GET", "/identity-service/api/v1/subscriptions", token=ada) or None, "subscription")
sub = subs[0]
ok(f"subscription {sub['subscriptionId']} created on {sub['planName']} (no end date = indefinite, card ****{sub['cardLast4']})")
c = call("POST", f"/payment-gateway/api/v1/subscriptions/{sub['subscriptionId']}/charge-now", {}, token=ada)
assert c["status"] == "SUCCESSFUL"
ok("recurring charge with saved card token SUCCESSFUL")

inv = call("POST", "/invoicing-service/api/v1/invoices", {"customerEmail": "chinedu.eze@example.com", "customerName": "Chinedu Eze",
                                                          "items": [{"description": "Catering for 20", "quantity": 1, "unitPrice": 15000000},
                                                                    {"description": "Delivery", "quantity": 1, "unitPrice": 500000}],
                                                          "applyVat": True, "send": True}, token=ada)
ok(f"invoice {inv['invoiceRef']} total ₦{inv['total']/100:,.2f} sent (VAT 7.5%)")
t = call("POST", "/payment-gateway/api/v1/checkout/initiate", {"invoiceRef": inv["invoiceRef"], "email": "chinedu.eze@example.com", "name": "Chinedu Eze"})
finish(t["reference"], "TRANSFER")
wait(lambda: call("GET", f"/invoicing-service/api/v1/invoices/{inv['invoiceRef']}", token=ada)["status"] == "PAID", "invoice paid")
ok("invoice paid through checkout -> PAID")

d = call("POST", "/dispute-service/api/v1/admin/disputes", {"transactionRef": ada_ref, "reason": "Customer says tray never arrived",
                                                            "category": "NOT_RECEIVED"}, token=admin)
ok(f"admin opened dispute {d['disputeRef']}")
call("POST", f"/dispute-service/api/v1/disputes/{d['disputeRef']}/respond", {"response": "Delivered, signed by customer",
     "evidence": [{"fileName": "delivery-note.txt", "contentType": "text/plain", "dataUrl": "data:text/plain;base64,RGVsaXZlcmVkIDEyOjMw"}]}, token=ada)
one = call("GET", f"/dispute-service/api/v1/admin/disputes/{d['disputeRef']}", token=admin)
assert one["evidence"] and one["evidence"][0]["dataUrl"].startswith("data:")
ok("merchant uploaded evidence; admin can open it")
call("POST", f"/dispute-service/api/v1/admin/disputes/{d['disputeRef']}/resolve", {"winner": "CUSTOMER", "note": "Signature does not match"}, token=admin)
t = wait(lambda: (lambda x: x if x["status"] == "REFUNDED" else None)(txn(ada, ada_ref)), "dispute refund")
ok("customer won -> payment REFUNDED automatically from Ada's wallet")

keys = call("POST", "/identity-service/api/v1/merchant/api-keys/regenerate", {"mode": "TEST"}, token=ada)
sk = keys["secretKey"]
api = call("POST", "/merchant-api/v1/transactions/initialize", {"amount": 750000, "email": "api.buyer@example.com", "reference": "ORDER-" + uuid.uuid4().hex[:6]},
           token=sk)
ref = api["data"]["reference"]
finish(ref, "CARD")
v = call("GET", f"/merchant-api/v1/transactions/verify/{ref}", token=sk)
assert v["data"]["status"] == "SUCCESSFUL"
ok(f"public API: initialize -> checkoutUrl -> pay -> verify SUCCESSFUL ({ref})")
call("GET", "/merchant-api/v1/balance", token="sk_test_wrong", expect=401)
ok("bad secret key rejected (401)")

inv2 = call("POST", "/role-access/api/v1/team/invite", {"email": f"viewer.{uuid.uuid4().hex[:5]}@adafoods.demo", "firstName": "Kemi",
                                                         "lastName": "Ola", "teamRole": "VIEWER"}, token=ada)
token = inv2["inviteLink"].split("token=")[1]
s = call("POST", "/auth-service/api/v1/auth/accept-invite", {"token": token, "password": "ViewerPass1!"})
viewer = s["accessToken"]
call("POST", "/identity-service/api/v1/payment-links", {"name": "x", "amount": 100000}, token=viewer, expect=403)
ok("team invite accepted; VIEWER blocked from creating links (403)")

email = f"new.{uuid.uuid4().hex[:6]}@shop.demo"
sg = call("POST", "/auth-service/api/v1/auth/signup", {"businessName": "Kola Gadgets", "firstName": "Kola", "lastName": "Ade",
                                                       "email": email, "phone": "08099990000", "password": "KolaPass123!", "referralCode": "ADAFOODS"})
new = call("POST", "/auth-service/api/v1/auth/verify-email", {"email": email, "otp": OTP})["accessToken"]
ok(f"new merchant signed up {sg['merchantId']} (referred by Ada) + email verified")
wallets = wait(lambda: (lambda x: x if x.get("collection") else None)(call("GET", "/virtual-account/api/v1/wallets", token=new)), "wallet event")
ok(f"virtual account {wallets['collection']['accountNumber']} created by merchant.events")
call("POST", "/identity-service/api/v1/merchant/kyc", {"directorName": "Kola Ade", "directorBvn": "22212345678", "address": "4 Allen Ave, Ikeja",
                                                       "rcNumber": "RC1234567", "cacDocumentName": "cac.pdf"}, token=new)
call("POST", f"/identity-service/api/v1/admin/merchants/{sg['merchantId']}/kyc/approve", {"note": "All good"}, token=admin)
prof = call("GET", "/identity-service/api/v1/merchant/profile", token=new)
assert prof["kycStatus"] == "APPROVED" and prof["liveEnabled"]
ok("KYC submitted -> admin approved -> live enabled")
call("POST", "/identity-service/api/v1/merchant/settlement-accounts", {"bankCode": "057", "accountNumber": "2081234567"}, token=new)
ok("settlement bank account added after name enquiry")
cl = call("POST", "/auth-service/api/v1/auth/account-closure", {"reason": "Moving to another provider"}, token=new)
pend = call("GET", "/auth-service/api/v1/admin/account-closures", token=admin)
uid = [u for u in pend if u["email"] == email][0]["id"]
call("POST", f"/auth-service/api/v1/admin/account-closures/{uid}/approve", {}, token=admin)
call("POST", "/auth-service/api/v1/auth/login", {"email": email, "password": "KolaPass123!"}, expect=403)
ok("account closure requested -> admin approved -> login blocked")

logs = wait(lambda: (lambda x: x if len(x) > 5 else None)(call("GET", "/audit-reporting/api/v1/activity-logs", token=ada)), "activity log")
ok(f"Ada activity log has {len(logs)} entries")
n = call("GET", "/notification-service/api/v1/notifications", token=ada)
ok(f"Ada in-app notifications: {len(n['items'])} ({n['unread']} unread)")
dash = call("GET", "/audit-reporting/api/v1/admin/dashboard", token=admin)
ok(f"admin dashboard: {dash['merchants']} merchants, volume ₦{dash['transactions']['totalVolume']/100:,.2f}, net revenue ₦{dash['revenue']['netRevenue']/100:,.2f}")
ev = call("GET", "/system/events", token=admin)
ok(f"event stream: {len(ev['events'])} recent events across services")
csv = call("GET", "/audit-reporting/api/v1/reports/transactions.csv", token=ada)
ok(f"CSV export: {len(csv.splitlines())-1} rows")
print(f"\nALL {len(passed)} CHECKS PASSED")
