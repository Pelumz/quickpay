package com.quickpay.va;

import com.quickpay.common.*;
import com.quickpay.common.events.EventHandler;
import com.quickpay.common.events.QpEvent;
import com.quickpay.common.events.Topics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Merchant wallets (collection + referral) on QuickPay MFB virtual accounts, and the payout orchestrator:
 * INSTANT when the merchant settles into a QuickPay MFB account, otherwise T+1 in the 01:00 Lagos batch.
 * Mirrors 3.0_VIRTUAL-ACCOUNT-ACQUIRING (WalletService.settleCredit + PayoutOrchestrator).
 */
@Slf4j
@Service
public class WalletService implements EventHandler {
    static final String QUICKPAY_BANK = "090999";
    private final WalletRepository wallets;
    private final WalletEntryRepository entries;
    private final QueuedPayoutRepository queue;
    private final ServiceClient client;
    private final Notify notify;
    private final Audit audit;
    private final TransactionTemplate tx;

    public WalletService(WalletRepository wallets, WalletEntryRepository entries, QueuedPayoutRepository queue, ServiceClient client,
                         Notify notify, Audit audit, TransactionTemplate tx) {
        this.wallets = wallets;
        this.entries = entries;
        this.queue = queue;
        this.client = client;
        this.notify = notify;
        this.audit = audit;
        this.tx = tx;
    }

    @Override
    public Set<String> topics() {
        return Set.of(Topics.MERCHANT);
    }

    @Override
    @Transactional
    public void handle(QpEvent e) {
        if ("MERCHANT_CREATED".equals(e.type())) {
            String mid = Maps.req(e.data(), "merchantId");
            String name = Maps.str(e.data(), "businessName");
            open(mid, name, "COLLECTION", "99" + Refs.digits(8));
            open(mid, name, "REFERRAL", "98" + Refs.digits(8));
            notify.email(mid, Maps.str(e.data(), "email"), "VIRTUAL_ACCOUNT_READY", "Your QuickPay collection account",
                    "Your collection wallet is ready on QuickPay MFB. Customers can pay you by bank transfer.");
        }
    }

    Wallet open(String merchantId, String name, String type, String number) {
        return wallets.findByMerchantIdAndWalletType(merchantId, type).orElseGet(() -> {
            Wallet w = new Wallet();
            w.setMerchantId(merchantId);
            w.setBusinessName(name);
            w.setWalletType(type);
            w.setAccountNumber(number);
            w.setAccountName(("QUICKPAY/" + (name == null ? merchantId : name)).toUpperCase());
            w.setBankName("QuickPay MFB");
            w.setCreatedAt(Instant.now());
            return wallets.save(w);
        });
    }

    Wallet wallet(String merchantId, String type) {
        return wallets.findByMerchantIdAndWalletType(merchantId, type)
                .orElseThrow(() -> ApiException.notFound("No " + type.toLowerCase() + " wallet for " + merchantId));
    }

    WalletEntry post(Wallet w, String direction, String category, long amount, String ref, String narration) {
        long next = "CREDIT".equals(direction) ? w.getBalance() + amount : w.getBalance() - amount;
        w.setBalance(next);
        wallets.save(w);
        WalletEntry e = new WalletEntry();
        e.setWalletId(w.getId());
        e.setMerchantId(w.getMerchantId());
        e.setWalletType(w.getWalletType());
        e.setDirection(direction);
        e.setCategory(category);
        e.setAmount(amount);
        e.setBalanceAfter(next);
        e.setReference(ref);
        e.setNarration(narration);
        e.setCreatedAt(Instant.now());
        return entries.save(e);
    }

    /** settlement-service: credit the merchant's net amount, then pay out (instant) or queue (T+1). */
    @Transactional
    public Map<String, Object> settle(Map<String, Object> b) {
        String merchantId = Maps.req(b, "merchantId");
        String settlementRef = Maps.req(b, "settlementRef");
        long amount = Maps.lng(b, "amount", 0);
        Wallet w = wallet(merchantId, "COLLECTION");
        if (!entries.existsByReferenceAndCategory(settlementRef, "SETTLEMENT")) {
            post(w, "CREDIT", "SETTLEMENT", amount, settlementRef,
                    "Payment " + Maps.str(b, "transactionRef") + " less fee " + Maps.lng(b, "fee", 0) / 100.0);
        }
        Map<String, Object> merchant = client.get("identity", "/internal/merchants/" + merchantId);
        @SuppressWarnings("unchecked")
        Map<String, Object> acct = (Map<String, Object>) merchant.get("primarySettlementAccount");
        if (acct == null) {
            enqueue(merchantId, settlementRef, amount, "No settlement bank account yet - stays in wallet");
            return Map.of("payoutType", "HELD", "destination", "Wallet (add a settlement account)");
        }
        String dest = acct.get("bankName") + " " + mask((String) acct.get("accountNumber"));
        if (QUICKPAY_BANK.equals(acct.get("bankCode"))) {
            Runnable instant = () -> CompletableFuture.runAsync(() -> payOutInstant(merchantId, settlementRef, amount, acct));
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        instant.run();
                    }
                });
            } else instant.run();
            return Map.of("payoutType", "INSTANT", "destination", dest);
        }
        enqueue(merchantId, settlementRef, amount, null);
        return Map.of("payoutType", "T+1", "destination", dest);
    }

    private void enqueue(String merchantId, String settlementRef, long amount, String note) {
        QueuedPayout q = new QueuedPayout();
        q.setMerchantId(merchantId);
        q.setSettlementRef(settlementRef);
        q.setAmount(amount);
        q.setStatus("QUEUED");
        q.setNote(note);
        q.setCreatedAt(Instant.now());
        queue.save(q);
    }

    void payOutInstant(String merchantId, String settlementRef, long amount, Map<String, Object> acct) {
        try {
            long pay = tx.execute(st -> {
                Wallet w = wallet(merchantId, "COLLECTION");
                long p = Math.min(amount, Math.max(0, w.getBalance()));
                if (p > 0) post(w, "DEBIT", "PAYOUT", p, settlementRef, "Instant settlement to " + acct.get("bankName"));
                return p;
            });
            Map<String, Object> res = pay > 0 ? sendPayout(merchantId, pay, acct, settlementRef, "SETTLEMENT_INSTANT") : Map.of();
            client.post("settlement", "/internal/settlements/settled", Map.of("settlementRefs", List.of(settlementRef),
                    "payoutRef", String.valueOf(res.getOrDefault("payoutRef", "OFFSET")),
                    "destination", acct.get("bankName") + " " + mask((String) acct.get("accountNumber"))));
            log.info("[PAYOUT INSTANT] {} {} kobo -> {}", merchantId, pay, acct.get("bankName"));
        } catch (Exception e) {
            log.warn("[PAYOUT INSTANT] failed for {}: {} (will be picked up by the T+1 batch)", settlementRef, e.getMessage());
            tx.executeWithoutResult(st -> {
                Wallet w = wallet(merchantId, "COLLECTION");
                if (entries.existsByReferenceAndCategory(settlementRef, "PAYOUT")
                        && !entries.existsByReferenceAndCategory(settlementRef, "PAYOUT_REVERSAL")) {
                    post(w, "CREDIT", "PAYOUT_REVERSAL", amount, settlementRef, "Instant payout failed - back to wallet");
                }
                enqueue(merchantId, settlementRef, amount, "Instant payout failed: " + e.getMessage());
            });
        }
    }

    private Map<String, Object> sendPayout(String merchantId, long amount, Map<String, Object> acct, String ref, String type) {
        Map<String, Object> req = new HashMap<>();
        req.put("merchantId", merchantId);
        req.put("amount", amount);
        req.put("bankCode", acct.get("bankCode"));
        req.put("bankName", acct.get("bankName"));
        req.put("accountNumber", acct.get("accountNumber"));
        req.put("accountName", acct.get("accountName"));
        req.put("reference", ref);
        req.put("type", type);
        return client.post("payout", "/internal/payouts/settlement", req);
    }

    /** T+1 batch: 01:00 Africa/Lagos every day. Admin can also run it now from the console. */
    @Scheduled(cron = "0 0 1 * * *", zone = "Africa/Lagos")
    public void nightly() {
        runBatch(null);
    }

    public Map<String, Object> runBatch(Principal admin) {
        String batchId = Refs.ref("BAT");
        Map<String, List<QueuedPayout>> byMerchant = new TreeMap<>();
        for (QueuedPayout q : queue.findByStatus("QUEUED")) byMerchant.computeIfAbsent(q.getMerchantId(), k -> new ArrayList<>()).add(q);
        List<Map<String, Object>> results = new ArrayList<>();
        for (var en : byMerchant.entrySet()) {
            String mid = en.getKey();
            List<QueuedPayout> items = en.getValue();
            try {
                Map<String, Object> merchant = client.get("identity", "/internal/merchants/" + mid);
                @SuppressWarnings("unchecked")
                Map<String, Object> acct = (Map<String, Object>) merchant.get("primarySettlementAccount");
                if (acct == null) {
                    results.add(Map.of("merchantId", mid, "result", "HELD - no settlement account"));
                    continue;
                }
                long pay = tx.execute(st -> {
                    Wallet w = wallet(mid, "COLLECTION");
                    long p = Math.max(0, w.getBalance());
                    if (p > 0) post(w, "DEBIT", "PAYOUT", p, batchId, "T+1 settlement batch to " + acct.get("bankName"));
                    return p;
                });
                Map<String, Object> res = pay > 0 ? sendPayout(mid, pay, acct, batchId + "-" + mid, "SETTLEMENT_T1") : Map.of();
                List<String> refs = items.stream().map(QueuedPayout::getSettlementRef).toList();
                client.post("settlement", "/internal/settlements/settled", Map.of("settlementRefs", refs,
                        "payoutRef", String.valueOf(res.getOrDefault("payoutRef", "OFFSET")),
                        "destination", acct.get("bankName") + " " + mask((String) acct.get("accountNumber"))));
                tx.executeWithoutResult(st -> items.forEach(q -> {
                    QueuedPayout f = queue.findById(q.getId()).orElseThrow();
                    f.setStatus("PAID");
                    f.setBatchId(batchId);
                    f.setProcessedAt(Instant.now());
                }));
                results.add(Map.of("merchantId", mid, "settlements", refs.size(), "paid", pay, "result", "PAID"));
            } catch (Exception e) {
                results.add(Map.of("merchantId", mid, "result", "FAILED - " + e.getMessage()));
            }
        }
        if (admin != null) audit.log(null, admin, "T1_BATCH_RUN", batchId + ": " + results.size() + " merchant(s)");
        log.info("[PAYOUT T+1] batch {} -> {}", batchId, results);
        return Map.of("batchId", batchId, "results", results);
    }

    @Transactional
    public Map<String, Object> refund(Map<String, Object> b) {
        String ref = Maps.req(b, "reference");
        long amount = Maps.lng(b, "amount", 0);
        Wallet w = wallet(Maps.req(b, "merchantId"), "COLLECTION");
        WalletEntry e = post(w, "DEBIT", "REFUND", amount, ref, "Refund " + ref + (b.get("reason") == null ? "" : " - " + b.get("reason")));
        return Map.of("balanceAfter", e.getBalanceAfter(), "note", e.getBalanceAfter() < 0
                ? "Wallet is negative; QuickPay recovers it from the next settlements" : "Debited from wallet");
    }

    @Transactional
    public Map<String, Object> referralCredit(Map<String, Object> b) {
        Wallet w = wallet(Maps.req(b, "merchantId"), "REFERRAL");
        String ref = Maps.req(b, "reference");
        if (entries.existsByReferenceAndCategory(ref, "REFERRAL")) return Map.of("duplicate", true);
        post(w, "CREDIT", "REFERRAL", Maps.lng(b, "amount", 0), ref, "Referral commission from " + Maps.str(b, "fromMerchant"));
        return Map.of("balance", w.getBalance());
    }

    /** payout-service: debit for a merchant transfer (amount + fee). */
    @Transactional
    public Map<String, Object> debit(Map<String, Object> b) {
        String type = Optional.ofNullable(Maps.str(b, "walletType")).orElse("COLLECTION");
        Wallet w = wallet(Maps.req(b, "merchantId"), type);
        long amount = Maps.lng(b, "amount", 0);
        if (w.getBalance() < amount) throw ApiException.bad("Insufficient balance. Available: NGN " + String.format("%,.2f", w.getBalance() / 100.0));
        WalletEntry e = post(w, "DEBIT", Optional.ofNullable(Maps.str(b, "category")).orElse("TRANSFER_OUT"), amount,
                Maps.req(b, "reference"), Maps.str(b, "narration"));
        return Map.of("balanceAfter", e.getBalanceAfter());
    }

    @Transactional
    public Map<String, Object> creditBack(Map<String, Object> b) {
        String type = Optional.ofNullable(Maps.str(b, "walletType")).orElse("COLLECTION");
        Wallet w = wallet(Maps.req(b, "merchantId"), type);
        WalletEntry e = post(w, "CREDIT", "REVERSAL", Maps.lng(b, "amount", 0), Maps.req(b, "reference"), Maps.str(b, "narration"));
        return Map.of("balanceAfter", e.getBalanceAfter());
    }

    public Map<String, Object> lookup(String accountNumber) {
        Wallet w = wallets.findByAccountNumber(accountNumber).orElseThrow(() -> ApiException.notFound("Account not found"));
        return Map.of("accountNumber", w.getAccountNumber(), "accountName", w.getAccountName(), "merchantId", w.getMerchantId());
    }

    public Map<String, Object> overview(String merchantId) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (Wallet w : wallets.findByMerchantId(merchantId)) m.put(w.getWalletType().toLowerCase(), view(w));
        m.put("queuedForT1", queue.findByMerchantIdAndStatus(merchantId, "QUEUED").stream().mapToLong(QueuedPayout::getAmount).sum());
        return m;
    }

    public List<Map<String, Object>> entries(String merchantId) {
        return entries.findTop200ByMerchantIdOrderByIdDesc(merchantId).stream().map(e -> {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("id", e.getId());
            v.put("walletType", e.getWalletType());
            v.put("direction", e.getDirection());
            v.put("category", e.getCategory());
            v.put("amount", e.getAmount());
            v.put("balanceAfter", e.getBalanceAfter());
            v.put("reference", e.getReference());
            v.put("narration", e.getNarration());
            v.put("createdAt", e.getCreatedAt().toString());
            return v;
        }).toList();
    }

    public List<Map<String, Object>> allWallets() {
        return wallets.findAll().stream().map(WalletService::view).toList();
    }

    public List<Map<String, Object>> queueView() {
        return queue.findTop100ByOrderByIdDesc().stream().map(q -> {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("merchantId", q.getMerchantId());
            v.put("settlementRef", q.getSettlementRef());
            v.put("amount", q.getAmount());
            v.put("status", q.getStatus());
            v.put("batchId", q.getBatchId());
            v.put("note", q.getNote());
            v.put("createdAt", q.getCreatedAt().toString());
            v.put("processedAt", q.getProcessedAt() == null ? null : q.getProcessedAt().toString());
            return v;
        }).toList();
    }

    static Map<String, Object> view(Wallet w) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("merchantId", w.getMerchantId());
        v.put("businessName", w.getBusinessName());
        v.put("type", w.getWalletType());
        v.put("accountNumber", w.getAccountNumber());
        v.put("accountName", w.getAccountName());
        v.put("bankName", w.getBankName());
        v.put("balance", w.getBalance());
        return v;
    }

    static String mask(String n) {
        return n == null || n.length() < 4 ? n : "****" + n.substring(n.length() - 4);
    }
}
