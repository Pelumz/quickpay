package com.quickpay.settlement;

import com.quickpay.common.Auth;
import com.quickpay.common.Maps;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class SettlementController {
    private final SettlementService service;

    public SettlementController(SettlementService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/settlements")
    public List<Map<String, Object>> list(HttpServletRequest r) {
        return service.list(Auth.merchantId(r));
    }

    @GetMapping("/api/v1/settlements/summary")
    public Map<String, Object> summary(HttpServletRequest r) {
        return service.summary(Auth.merchantId(r));
    }

    @GetMapping("/api/v1/referral/earnings")
    public Map<String, Object> referral(HttpServletRequest r) {
        return service.referralEarnings(Auth.merchantId(r));
    }

    @GetMapping("/api/v1/admin/settlements")
    public List<Map<String, Object>> all(HttpServletRequest r) {
        Auth.admin(r);
        return service.list(null);
    }

    @GetMapping("/api/v1/admin/revenue")
    public Map<String, Object> revenue(HttpServletRequest r) {
        Auth.admin(r);
        return service.revenue();
    }

    @GetMapping("/api/v1/admin/pricing")
    public List<Map<String, Object>> pricing(HttpServletRequest r) {
        Auth.admin(r);
        return service.pricingList();
    }

    @PutMapping("/api/v1/admin/pricing")
    public List<Map<String, Object>> setDefault(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        return service.setPricing(Auth.admin(r), null, b);
    }

    @PutMapping("/api/v1/admin/pricing/{merchantId}")
    public List<Map<String, Object>> setMerchant(HttpServletRequest r, @PathVariable String merchantId, @RequestBody Map<String, Object> b) {
        return service.setPricing(Auth.admin(r), merchantId, b);
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/internal/settlements/settled")
    public Map<String, Object> settled(@RequestBody Map<String, Object> b) {
        return service.markSettled((List<String>) b.get("settlementRefs"), Maps.str(b, "payoutRef"), Maps.str(b, "destination"));
    }

    @GetMapping("/internal/revenue")
    public Map<String, Object> internalRevenue() {
        return service.revenue();
    }

    @GetMapping("/internal/settlements/summary")
    public Map<String, Object> internalSummary(@RequestParam String merchantId) {
        return service.summary(merchantId);
    }
}
