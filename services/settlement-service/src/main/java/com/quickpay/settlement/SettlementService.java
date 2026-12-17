package com.quickpay.settlement;

import com.quickpay.common.*;
import com.quickpay.common.events.EventBus;
import com.quickpay.common.events.EventHandler;
import com.quickpay.common.events.QpEvent;
import com.quickpay.common.events.Topics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;

/**
 * Takes the fee on every successful payment, pays the referrer, credits the merchant's wallet and keeps
 * payment-gateway told about the settlement status. Mirrors WAYAPAY-SETTLEMENT-SERVICE.
 */
@Slf4j
@Service
public class SettlementService implements EventHandler, ApplicationRunner {
    private final SettlementRepository settlements;
    private final PricingRepository pricing;
    private final ServiceClient client;
    private final EventBus bus;
    private final Audit audit;
    private final TransactionTemplate tx;

    public SettlementService(SettlementRepository settlements, PricingRepository pricing, ServiceClient client, EventBus bus, Audit audit,
                             TransactionTemplate tx) {
        this.tx = tx;
        this.settlements = settlements;
        this.pricing = pricing;
        this.client = client;
        this.bus = bus;
        this.audit = audit;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (pricing.findByScopeKey("DEFAULT").isEmpty()) {
            Pricing p = new Pricing();
            p.setScopeKey("DEFAULT");
            p.setFeePercent(new BigDecimal("1.500"));
            p.setReferralPercent(new BigDecimal("0.200"));
            p.setFeeCap(null);
            p.setUpdatedAt(Instant.now());
            p.setUpdatedBy("system");
            pricing.save(p);
        }
    }

    @Override
    public Set<String> topics() {
        return Set.of(Topics.SETTLEMENT);
    }

    @Override
    public void handle(QpEvent e) {
        if ("PAYMENT_SUCCESSFUL".equals(e.type())) onPayment(e.data());
    }

    void onPayment(Map<String, Object> d) {
        String ref = Maps.req(d, "reference");
        if (settlements.findByTransactionRef(ref).isPresent()) return;
        String merchantId = Maps.req(d, "merchantId");
        long amount = Maps.lng(d, "amount", 0);
        Pricing p = effective(merchantId);
        long fee = BigDecimal.valueOf(amount).multiply(p.getFeePercent()).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValue();
        if (p.getFeeCap() != null && p.getFeeCap() > 0) fee = Math.min(fee, p.getFeeCap());
        Map<String, Object> merchant = client.get("identity", "/internal/merchants/" + merchantId);
        String referrer = (String) merchant.get("referredBy");
        long referral = 0;
        if (referrer != null && !"TEST".equals(Maps.str(d, "mode"))) {
            referral = BigDecimal.valueOf(amount).multiply(p.getReferralPercent()).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValue();
            referral = Math.min(referral, fee);
        }
        Settlement s = new Settlement();
        s.setSettlementRef(Refs.ref("STL"));
        s.setTransactionRef(ref);
        s.setMerchantId(merchantId);
        s.setBusinessName((String) merchant.get("businessName"));
        s.setMode(Maps.str(d, "mode"));
        s.setChannel(Maps.str(d, "channel"));
        s.setAmount(amount);
        s.setFeePercent(p.getFeePercent());
        s.setFee(fee);
        s.setReferralCommission(referral);
        s.setReferrerMerchantId(referral > 0 ? referrer : null);
        s.setNetAmount(amount - fee);
        s.setStatus("IN_WALLET");
        s.setCreatedAt(Instant.now());
        // Commit the settlement row before calling the wallet: an instant payout may call back straight away.
        tx.executeWithoutResult(st -> settlements.save(s));
        Map<String, Object> res = client.post("va", "/internal/wallets/settle", Map.of("merchantId", merchantId, "amount", s.getNetAmount(),
                "settlementRef", s.getSettlementRef(), "transactionRef", ref, "gross", amount, "fee", fee, "mode", String.valueOf(s.getMode())));
        if (s.getReferralCommission() > 0) {
            client.post("va", "/internal/wallets/referral-credit", Map.of("merchantId", referrer, "amount", s.getReferralCommission(),
                    "reference", s.getSettlementRef(), "fromMerchant", s.getBusinessName()));
        }
        tx.executeWithoutResult(st -> {
            Settlement fresh = settlements.findBySettlementRef(s.getSettlementRef()).orElseThrow();
            fresh.setPayoutType(Maps.str(res, "payoutType"));
            if (fresh.getDestination() == null) fresh.setDestination(Maps.str(res, "destination"));
            Map<String, Object> ev = new HashMap<>();
            ev.put("reference", ref);
            ev.put("settlementStatus", "IN_WALLET");
            ev.put("settlementReferenceId", fresh.getSettlementRef());
            ev.put("fee", fresh.getFee());
            ev.put("netAmount", fresh.getNetAmount());
            bus.publish(Topics.PAYMENT_GATEWAY, "UPDATE_TRANSACTION_AFTER_SETTLEMENT", ev);
        });
        long fee2 = fee;
        log.info("[SETTLEMENT] {} fee {} net {} -> wallet ({})", ref, fee2, s.getNetAmount(), res.get("payoutType"));
    }

    /** virtual-account-service paid the money out to the merchant's bank. */
    @Transactional
    public Map<String, Object> markSettled(List<String> refs, String payoutRef, String destination) {
        int n = 0;
        for (String r : refs) {
            Settlement s = settlements.findBySettlementRef(r).orElse(null);
            if (s == null || "SETTLED".equals(s.getStatus())) continue;
            s.setStatus("SETTLED");
            s.setSettledAt(Instant.now());
            s.setPayoutRef(payoutRef);
            if (destination != null) s.setDestination(destination);
            n++;
            Map<String, Object> ev = new HashMap<>();
            ev.put("reference", s.getTransactionRef());
            ev.put("settlementStatus", "SETTLED");
            ev.put("settlementReferenceId", s.getSettlementRef());
            ev.put("settledAt", s.getSettledAt().toString());
            ev.put("fee", s.getFee());
            ev.put("netAmount", s.getNetAmount());
            bus.publish(Topics.PAYMENT_GATEWAY, "UPDATE_TRANSACTION_AFTER_SETTLEMENT", ev);
        }
        return Map.of("settled", n);
    }

    Pricing effective(String merchantId) {
        return pricing.findByScopeKey("MERCHANT:" + merchantId).orElseGet(() -> pricing.findByScopeKey("DEFAULT").orElseThrow());
    }

    public List<Map<String, Object>> list(String merchantId) {
        return (merchantId == null ? settlements.findAllByOrderByIdDesc() : settlements.findByMerchantIdOrderByIdDesc(merchantId))
                .stream().map(SettlementService::view).toList();
    }

    public Map<String, Object> summary(String merchantId) {
        List<Settlement> all = settlements.findByMerchantIdOrderByIdDesc(merchantId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalSettled", all.stream().filter(s -> "SETTLED".equals(s.getStatus())).mapToLong(Settlement::getNetAmount).sum());
        m.put("pendingSettlement", all.stream().filter(s -> !"SETTLED".equals(s.getStatus())).mapToLong(Settlement::getNetAmount).sum());
        m.put("totalFees", all.stream().mapToLong(Settlement::getFee).sum());
        m.put("count", all.size());
        Optional<Settlement> last = all.stream().filter(s -> s.getSettledAt() != null).max(Comparator.comparing(Settlement::getSettledAt));
        m.put("lastSettlement", last.map(SettlementService::view).orElse(null));
        Pricing p = effective(merchantId);
        m.put("feePercent", p.getFeePercent());
        m.put("feeCap", p.getFeeCap());
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of("Africa/Lagos"));
        ZonedDateTime next = now.toLocalDate().atTime(1, 0).atZone(now.getZone());
        if (!next.isAfter(now)) next = next.plusDays(1);
        m.put("nextBatchAt", next.toOffsetDateTime().toString());
        return m;
    }

    public Map<String, Object> referralEarnings(String merchantId) {
        List<Settlement> list = settlements.findByReferrerMerchantIdOrderByIdDesc(merchantId);
        return Map.of("total", list.stream().mapToLong(Settlement::getReferralCommission).sum(),
                "referralPercent", effective(merchantId).getReferralPercent(),
                "items", list.stream().map(s -> Map.of("settlementRef", s.getSettlementRef(), "fromMerchant", s.getBusinessName(),
                        "transactionAmount", s.getAmount(), "commission", s.getReferralCommission(), "createdAt", s.getCreatedAt().toString())).toList());
    }

    public Map<String, Object> revenue() {
        List<Settlement> all = settlements.findAllByOrderByIdDesc();
        long fees = all.stream().mapToLong(Settlement::getFee).sum();
        long ref = all.stream().mapToLong(Settlement::getReferralCommission).sum();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("grossVolume", all.stream().mapToLong(Settlement::getAmount).sum());
        m.put("feeIncome", fees);
        m.put("referralPaid", ref);
        m.put("netRevenue", fees - ref);
        m.put("settledToMerchants", all.stream().filter(s -> "SETTLED".equals(s.getStatus())).mapToLong(Settlement::getNetAmount).sum());
        m.put("awaitingPayout", all.stream().filter(s -> !"SETTLED".equals(s.getStatus())).mapToLong(Settlement::getNetAmount).sum());
        return m;
    }

    public List<Map<String, Object>> pricingList() {
        return pricing.findAll().stream().map(p -> {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("scope", p.getScopeKey());
            v.put("merchantId", p.getMerchantId());
            v.put("feePercent", p.getFeePercent());
            v.put("feeCap", p.getFeeCap());
            v.put("referralPercent", p.getReferralPercent());
            v.put("updatedAt", p.getUpdatedAt().toString());
            v.put("updatedBy", p.getUpdatedBy());
            return v;
        }).toList();
    }

    @Transactional
    public List<Map<String, Object>> setPricing(Principal admin, String merchantId, Map<String, Object> b) {
        String key = merchantId == null ? "DEFAULT" : "MERCHANT:" + merchantId;
        Pricing p = pricing.findByScopeKey(key).orElseGet(() -> {
            Pricing n = new Pricing();
            n.setScopeKey(key);
            n.setMerchantId(merchantId);
            Pricing d = pricing.findByScopeKey("DEFAULT").orElseThrow();
            n.setReferralPercent(d.getReferralPercent());
            return n;
        });
        BigDecimal fee = new BigDecimal(Maps.req(b, "feePercent"));
        if (fee.compareTo(BigDecimal.ZERO) < 0 || fee.compareTo(BigDecimal.TEN) > 0) throw ApiException.bad("Fee must be between 0% and 10%");
        p.setFeePercent(fee);
        long cap = Maps.lng(b, "feeCap", 0);
        p.setFeeCap(cap > 0 ? cap : null);
        if (b.get("referralPercent") != null) p.setReferralPercent(new BigDecimal(Maps.str(b, "referralPercent")));
        p.setUpdatedAt(Instant.now());
        p.setUpdatedBy(admin.email());
        pricing.save(p);
        audit.log(merchantId, admin, "PRICING_UPDATED", key + " fee " + fee + "%");
        return pricingList();
    }

    static Map<String, Object> view(Settlement s) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("settlementRef", s.getSettlementRef());
        v.put("transactionRef", s.getTransactionRef());
        v.put("merchantId", s.getMerchantId());
        v.put("businessName", s.getBusinessName());
        v.put("mode", s.getMode());
        v.put("channel", s.getChannel());
        v.put("amount", s.getAmount());
        v.put("feePercent", s.getFeePercent());
        v.put("fee", s.getFee());
        v.put("referralCommission", s.getReferralCommission());
        v.put("netAmount", s.getNetAmount());
        v.put("payoutType", s.getPayoutType());
        v.put("status", s.getStatus());
        v.put("payoutRef", s.getPayoutRef());
        v.put("destination", s.getDestination());
        v.put("createdAt", s.getCreatedAt().toString());
        v.put("settledAt", s.getSettledAt() == null ? null : s.getSettledAt().toString());
        return v;
    }
}
