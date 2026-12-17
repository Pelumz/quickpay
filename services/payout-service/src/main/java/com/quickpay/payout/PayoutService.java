package com.quickpay.payout;

import com.quickpay.common.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;

@Service
public class PayoutService {
    private final PayoutRepository payouts;
    private final TransactionPinRepository pins;
    private final ServiceClient client;
    private final Notify notify;
    private final Audit audit;
    private final TransactionTemplate tx;
    private final long reviewAbove;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);

    public PayoutService(PayoutRepository payouts, TransactionPinRepository pins, ServiceClient client, Notify notify, Audit audit,
                         TransactionTemplate tx, @Value("${QP_PAYOUT_REVIEW_ABOVE:500000000}") long reviewAbove) {
        this.payouts = payouts;
        this.pins = pins;
        this.client = client;
        this.notify = notify;
        this.audit = audit;
        this.tx = tx;
        this.reviewAbove = reviewAbove;
    }

    public Map<String, Object> pinStatus(String merchantId) {
        return Map.of("hasPin", pins.existsById(merchantId));
    }

    @Transactional
    public Map<String, Object> setPin(Principal p, String merchantId, String pin, String currentPin) {
        if (pin == null || !pin.matches("\\d{4}")) throw ApiException.bad("PIN must be 4 digits");
        TransactionPin tp = pins.findById(merchantId).orElse(null);
        if (tp != null) {
            if (currentPin == null || !encoder.matches(currentPin, tp.getPinHash())) throw ApiException.bad("Current PIN is wrong");
        } else {
            tp = new TransactionPin();
            tp.setMerchantId(merchantId);
        }
        tp.setPinHash(encoder.encode(pin));
        tp.setFailedAttempts(0);
        tp.setLockedUntil(null);
        tp.setUpdatedAt(Instant.now());
        pins.save(tp);
        audit.log(merchantId, p, "TRANSACTION_PIN_SET", "Transaction PIN set/changed");
        return Map.of("hasPin", true);
    }

    private void checkPin(String merchantId, String pin) {
        Boolean ok = tx.execute(st -> {
            TransactionPin tp = pins.findById(merchantId).orElseThrow(() -> ApiException.bad("Set a transaction PIN in Settings first"));
            if (tp.getLockedUntil() != null && tp.getLockedUntil().isAfter(Instant.now()))
                throw ApiException.forbidden("PIN locked after 3 wrong tries. Try again in 30 minutes.");
            if (pin == null || !encoder.matches(pin, tp.getPinHash())) {
                tp.setFailedAttempts(tp.getFailedAttempts() + 1);
                if (tp.getFailedAttempts() >= 3) tp.setLockedUntil(Instant.now().plusSeconds(1800));
                return false;
            }
            tp.setFailedAttempts(0);
            return true;
        });
        if (!Boolean.TRUE.equals(ok)) throw ApiException.bad("Wrong transaction PIN");
    }

    public Map<String, Object> transfer(Principal p, String merchantId, Map<String, Object> b) {
        checkPin(merchantId, Maps.str(b, "pin"));
        return one(p, merchantId, b, null);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> bulk(Principal p, String merchantId, Map<String, Object> b) {
        checkPin(merchantId, Maps.str(b, "pin"));
        List<Map<String, Object>> items = (List<Map<String, Object>>) b.getOrDefault("items", List.of());
        if (items.isEmpty() || items.size() > 100) throw ApiException.bad("Send between 1 and 100 transfers");
        String batch = Refs.ref("BLK");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> it : items) {
            try {
                out.add(one(p, merchantId, it, batch));
            } catch (ApiException e) {
                out.add(Map.of("accountNumber", String.valueOf(it.get("accountNumber")), "status", "REJECTED", "failureReason", e.getMessage()));
            }
        }
        audit.log(merchantId, p, "BULK_TRANSFER", batch + ": " + items.size() + " transfers");
        return Map.of("batchRef", batch, "results", out);
    }

    private Map<String, Object> one(Principal p, String merchantId, Map<String, Object> b, String batch) {
        String bankCode = Maps.req(b, "bankCode");
        String account = Maps.req(b, "accountNumber");
        long amount = Maps.lng(b, "amount", 0);
        if (amount < 10_000) throw ApiException.bad("Minimum transfer is NGN 100");
        String wallet = Optional.ofNullable(Maps.str(b, "sourceWallet")).orElse("COLLECTION").toUpperCase();
        Map<String, Object> ne = Banks.enquire(client, bankCode, account);
        long fee = Banks.fee(bankCode, amount);
        Payout po = new Payout();
        po.setPayoutRef(Refs.ref("PO"));
        po.setMerchantId(merchantId);
        po.setPayoutType("TRANSFER");
        po.setSourceWallet(wallet);
        po.setAmount(amount);
        po.setFee(fee);
        po.setBankCode(bankCode);
        po.setBankName((String) ne.get("bankName"));
        po.setAccountNumber(account);
        po.setAccountName((String) ne.get("accountName"));
        po.setNarration(Maps.str(b, "narration"));
        po.setBatchRef(batch);
        po.setInitiatedBy(p.email());
        po.setCreatedAt(Instant.now());
        client.post("va", "/internal/wallets/debit", Map.of("merchantId", merchantId, "amount", amount + fee, "reference", po.getPayoutRef(),
                "walletType", wallet, "narration", "Transfer to " + po.getAccountName() + " (" + po.getBankName() + ") incl. fee"));
        if (amount > reviewAbove) {
            po.setStatus("HELD_FOR_REVIEW");
            payouts.save(po);
            audit.log(merchantId, p, "TRANSFER_HELD", po.getPayoutRef() + " above review limit");
            notify.inApp(merchantId, "TRANSFER_HELD", "Transfer held for review",
                    "NGN " + naira(amount) + " to " + po.getAccountName() + " is waiting for QuickPay compliance approval.");
            return view(po);
        }
        complete(po);
        payouts.save(po);
        audit.log(merchantId, p, "TRANSFER", po.getPayoutRef() + " NGN " + naira(amount) + " to " + po.getAccountName() + " " + po.getStatus());
        return view(po);
    }

    private void complete(Payout po) {
        po.setSessionId(Banks.session());
        if (po.getAccountNumber().endsWith("9999")) {
            po.setStatus("FAILED");
            po.setFailureReason("Beneficiary bank not available (NIP 91)");
            client.post("va", "/internal/wallets/credit-back", Map.of("merchantId", po.getMerchantId(), "amount", po.getAmount() + po.getFee(),
                    "reference", po.getPayoutRef(), "walletType", po.getSourceWallet(), "narration", "Reversal: transfer failed"));
        } else {
            po.setStatus("SUCCESSFUL");
            po.setCompletedAt(Instant.now());
            notify.inApp(po.getMerchantId(), "TRANSFER_SUCCESS", "Transfer successful",
                    "NGN " + naira(po.getAmount()) + " sent to " + po.getAccountName() + " (" + po.getBankName() + ")");
        }
    }

    @Transactional
    public Map<String, Object> review(Principal admin, String ref, boolean approve, String note) {
        Payout po = payouts.findByPayoutRef(ref).orElseThrow(() -> ApiException.notFound("Payout not found"));
        if (!"HELD_FOR_REVIEW".equals(po.getStatus())) throw ApiException.bad("Payout is not held");
        po.setReviewedBy(admin.email());
        if (approve) complete(po);
        else {
            po.setStatus("REJECTED");
            po.setFailureReason(note == null ? "Rejected by compliance" : note);
            client.post("va", "/internal/wallets/credit-back", Map.of("merchantId", po.getMerchantId(), "amount", po.getAmount() + po.getFee(),
                    "reference", po.getPayoutRef(), "walletType", po.getSourceWallet(), "narration", "Reversal: transfer rejected"));
        }
        audit.log(po.getMerchantId(), admin, approve ? "TRANSFER_APPROVED" : "TRANSFER_REJECTED", po.getPayoutRef());
        return view(po);
    }

    /** virtual-account-service: settlement payout to the merchant's own bank account. */
    @Transactional
    public Map<String, Object> settlementPayout(Map<String, Object> b) {
        String src = Maps.req(b, "reference");
        Optional<Payout> existing = payouts.findFirstBySourceReference(src);
        if (existing.isPresent()) return view(existing.get());
        Payout po = new Payout();
        po.setPayoutRef(Refs.ref("PO"));
        po.setMerchantId(Maps.req(b, "merchantId"));
        po.setPayoutType(Maps.req(b, "type"));
        po.setSourceWallet("COLLECTION");
        po.setAmount(Maps.lng(b, "amount", 0));
        po.setBankCode(Maps.req(b, "bankCode"));
        po.setBankName(Maps.str(b, "bankName"));
        po.setAccountNumber(Maps.req(b, "accountNumber"));
        po.setAccountName(Maps.str(b, "accountName"));
        po.setNarration("QuickPay settlement " + src);
        po.setSourceReference(src);
        po.setSessionId(Banks.session());
        po.setStatus("SUCCESSFUL");
        po.setInitiatedBy("system");
        po.setCreatedAt(Instant.now());
        po.setCompletedAt(Instant.now());
        payouts.save(po);
        String speed = "SETTLEMENT_INSTANT".equals(po.getPayoutType()) ? "instantly" : "in the T+1 batch";
        notify.inApp(po.getMerchantId(), "SETTLEMENT_PAID", "Settlement paid",
                "NGN " + naira(po.getAmount()) + " settled " + speed + " to " + po.getBankName() + " ****" + last4(po.getAccountNumber()));
        return view(po);
    }

    public List<Map<String, Object>> list(String merchantId) {
        return (merchantId == null ? payouts.findAllByOrderByIdDesc() : payouts.findByMerchantIdOrderByIdDesc(merchantId))
                .stream().map(PayoutService::view).toList();
    }

    static Map<String, Object> view(Payout p) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("payoutRef", p.getPayoutRef());
        v.put("merchantId", p.getMerchantId());
        v.put("type", p.getPayoutType());
        v.put("sourceWallet", p.getSourceWallet());
        v.put("amount", p.getAmount());
        v.put("fee", p.getFee());
        v.put("bankCode", p.getBankCode());
        v.put("bankName", p.getBankName());
        v.put("accountNumber", p.getAccountNumber());
        v.put("accountName", p.getAccountName());
        v.put("narration", p.getNarration());
        v.put("status", p.getStatus());
        v.put("sessionId", p.getSessionId());
        v.put("batchRef", p.getBatchRef());
        v.put("failureReason", p.getFailureReason());
        v.put("initiatedBy", p.getInitiatedBy());
        v.put("reviewedBy", p.getReviewedBy());
        v.put("createdAt", p.getCreatedAt().toString());
        v.put("completedAt", p.getCompletedAt() == null ? null : p.getCompletedAt().toString());
        return v;
    }

    static String naira(long k) {
        return String.format("%,.2f", k / 100.0);
    }

    static String last4(String s) {
        return s == null || s.length() < 4 ? s : s.substring(s.length() - 4);
    }
}
