package com.quickpay.payment;

import com.quickpay.common.*;
import com.quickpay.common.events.EventHandler;
import com.quickpay.common.events.QpEvent;
import com.quickpay.common.events.Topics;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
public class PaymentController implements EventHandler {
    private final PaymentService payments;
    private final Webhooks webhooks;

    public PaymentController(PaymentService payments, Webhooks webhooks) {
        this.payments = payments;
        this.webhooks = webhooks;
    }

    @PostMapping("/api/v1/checkout/initiate")
    public Map<String, Object> initiate(@RequestBody Map<String, Object> b) {
        return payments.initiate(b);
    }

    @GetMapping("/api/v1/checkout/transactions/{ref}")
    public Map<String, Object> checkout(@PathVariable String ref) {
        return payments.checkout(ref);
    }

    @PostMapping("/api/v1/checkout/transactions/{ref}/card")
    public Map<String, Object> card(@PathVariable String ref, @RequestBody Map<String, Object> b) {
        return payments.payCard(ref, b);
    }

    @PostMapping("/api/v1/checkout/transactions/{ref}/wallet")
    public Map<String, Object> wallet(@PathVariable String ref, @RequestBody Map<String, Object> b) {
        return payments.payWallet(ref, b);
    }

    @PostMapping("/api/v1/checkout/transactions/{ref}/otp")
    public Map<String, Object> otp(@PathVariable String ref, @RequestBody Map<String, Object> b) {
        return payments.verifyOtp(ref, Maps.req(b, "otp"));
    }

    @PostMapping("/api/v1/checkout/transactions/{ref}/transfer")
    public Map<String, Object> transfer(@PathVariable String ref) {
        return payments.startTransfer(ref);
    }

    @PostMapping("/api/v1/checkout/transactions/{ref}/ussd")
    public Map<String, Object> ussd(@PathVariable String ref, @RequestBody(required = false) Map<String, Object> b) {
        return payments.startUssd(ref, b == null ? null : Maps.str(b, "bank"));
    }

    @PostMapping("/api/v1/checkout/transactions/{ref}/confirm")
    public Map<String, Object> confirm(@PathVariable String ref) {
        return payments.confirmTransfer(ref);
    }

    @PostMapping("/api/v1/checkout/transactions/{ref}/cancel")
    public Map<String, Object> cancel(@PathVariable String ref) {
        return payments.cancel(ref);
    }

    @GetMapping("/api/v1/transactions")
    public List<Map<String, Object>> list(HttpServletRequest r, @RequestParam(required = false) String mode,
                                          @RequestParam(required = false) String status, @RequestParam(required = false) String q) {
        return payments.list(Auth.merchantId(r), mode, status, q);
    }

    @GetMapping("/api/v1/transactions/stats")
    public Map<String, Object> stats(HttpServletRequest r, @RequestParam(required = false) String mode) {
        return payments.stats(Auth.merchantId(r), mode);
    }

    @GetMapping("/api/v1/transactions/{ref}")
    public Map<String, Object> one(HttpServletRequest r, @PathVariable String ref) {
        Principal p = Auth.user(r);
        Txn t = payments.byRef(ref);
        if (!p.isAdmin() && !t.getMerchantId().equals(p.merchantId())) throw ApiException.notFound("Transaction not found");
        return payments.merchantView(t);
    }

    @PostMapping("/api/v1/transactions/{ref}/refund")
    public Map<String, Object> refund(HttpServletRequest r, @PathVariable String ref, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        Principal p = Auth.user(r);
        return payments.refund(p, p.isAdmin() ? null : p.merchantId(), ref, Maps.lng(b, "amount", 0), Maps.str(b, "reason"));
    }

    @PostMapping("/api/v1/subscriptions/{id}/charge-now")
    public Map<String, Object> chargeNow(HttpServletRequest r, @PathVariable String id) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        return payments.chargeNow(Auth.merchantId(r), id);
    }

    @GetMapping("/api/v1/webhooks/deliveries")
    public List<Map<String, Object>> deliveries(HttpServletRequest r) {
        return webhooks.list(Auth.merchantId(r)).stream().map(PaymentController::delivery).toList();
    }

    @PostMapping("/api/v1/webhooks/deliveries/{id}/retry")
    public Map<String, Object> retry(HttpServletRequest r, @PathVariable Long id) {
        return delivery(webhooks.retry(Auth.merchantId(r), id));
    }

    @GetMapping("/api/v1/admin/transactions")
    public List<Map<String, Object>> adminList(HttpServletRequest r, @RequestParam(required = false) String mode,
                                               @RequestParam(required = false) String status, @RequestParam(required = false) String q) {
        Auth.admin(r);
        return payments.list(null, mode, status, q);
    }

    @GetMapping("/api/v1/admin/transactions/stats")
    public Map<String, Object> adminStats(HttpServletRequest r, @RequestParam(required = false) String mode) {
        Auth.admin(r);
        return payments.stats(null, mode);
    }

    @PostMapping("/internal/transactions/initialize")
    public Map<String, Object> apiInit(@RequestBody Map<String, Object> b) {
        return payments.initializeFromApi(b);
    }

    @GetMapping("/internal/transactions/{ref}")
    public Map<String, Object> apiVerify(@PathVariable String ref, @RequestParam String merchantId) {
        Txn t = payments.byRef(ref);
        if (!t.getMerchantId().equals(merchantId)) throw ApiException.notFound("Transaction not found");
        return payments.merchantView(t);
    }

    @GetMapping("/internal/transactions/by-ref/{ref}")
    public Map<String, Object> byRef(@PathVariable String ref) {
        return payments.merchantView(payments.byRef(ref));
    }

    @GetMapping("/internal/transactions")
    public List<Map<String, Object>> apiList(@RequestParam(required = false) String merchantId) {
        return payments.list(merchantId == null || merchantId.isBlank() ? null : merchantId, null, null, null);
    }

    @GetMapping("/internal/stats")
    public Map<String, Object> internalStats(@RequestParam(required = false) String merchantId) {
        return payments.stats(merchantId, null);
    }

    @PostMapping("/internal/transactions/{ref}/refund")
    public Map<String, Object> internalRefund(@PathVariable String ref, @RequestBody Map<String, Object> b) {
        return payments.refund(null, null, ref, Maps.lng(b, "amount", 0), Maps.str(b, "reason"));
    }

    @Override
    public Set<String> topics() {
        return Set.of(Topics.PAYMENT_GATEWAY, Topics.DISPUTE);
    }

    @Override
    public void handle(QpEvent e) {
        if (Topics.PAYMENT_GATEWAY.equals(e.topic())) {
            payments.applySettlement(e.data());
        } else if ("DISPUTE_CUSTOMER_WON".equals(e.type())) {
            Txn t = payments.byRef(Maps.req(e.data(), "reference"));
            if (!"REFUNDED".equals(t.getStatus())) {
                payments.refund(null, null, t.getReference(), Maps.lng(e.data(), "amount", 0), "Dispute " + Maps.str(e.data(), "disputeRef"));
            }
        }
    }

    private static Map<String, Object> delivery(WebhookDelivery d) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", d.getId());
        v.put("reference", d.getReference());
        v.put("event", d.getEvent());
        v.put("url", d.getUrl());
        v.put("statusCode", d.getStatusCode());
        v.put("success", d.isSuccess());
        v.put("attempts", d.getAttempts());
        v.put("error", d.getError());
        v.put("payload", d.getPayload());
        v.put("createdAt", d.getCreatedAt().toString());
        return v;
    }
}
