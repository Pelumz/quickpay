package com.quickpay.payout;

import com.quickpay.common.Auth;
import com.quickpay.common.Maps;
import com.quickpay.common.ServiceClient;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class PayoutController {
    private final PayoutService service;
    private final ServiceClient client;

    public PayoutController(PayoutService service, ServiceClient client) {
        this.service = service;
        this.client = client;
    }

    @GetMapping("/api/v1/banks")
    public List<Map<String, Object>> banks() {
        return Banks.list();
    }

    @PostMapping("/api/v1/banks/name-enquiry")
    public Map<String, Object> enquiry(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.user(r);
        return Banks.enquire(client, Maps.req(b, "bankCode"), Maps.req(b, "accountNumber"));
    }

    @GetMapping("/api/v1/payouts/pin")
    public Map<String, Object> pin(HttpServletRequest r) {
        return service.pinStatus(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/payouts/pin")
    public Map<String, Object> setPin(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER");
        return service.setPin(Auth.user(r), Auth.merchantId(r), Maps.req(b, "pin"), Maps.str(b, "currentPin"));
    }

    @GetMapping("/api/v1/payouts")
    public List<Map<String, Object>> list(HttpServletRequest r) {
        return service.list(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/payouts/transfer")
    public Map<String, Object> transfer(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        return service.transfer(Auth.user(r), Auth.merchantId(r), b);
    }

    @PostMapping("/api/v1/payouts/bulk")
    public Map<String, Object> bulk(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        return service.bulk(Auth.user(r), Auth.merchantId(r), b);
    }

    @GetMapping("/api/v1/admin/payouts")
    public List<Map<String, Object>> all(HttpServletRequest r) {
        Auth.admin(r);
        return service.list(null);
    }

    @PostMapping("/api/v1/admin/payouts/{ref}/{decision}")
    public Map<String, Object> review(HttpServletRequest r, @PathVariable String ref, @PathVariable String decision,
                                      @RequestBody(required = false) Map<String, Object> b) {
        return service.review(Auth.admin(r), ref, "approve".equals(decision), b == null ? null : Maps.str(b, "note"));
    }

    @PostMapping("/internal/banks/name-enquiry")
    public Map<String, Object> internalEnquiry(@RequestBody Map<String, Object> b) {
        return Banks.enquire(client, Maps.req(b, "bankCode"), Maps.req(b, "accountNumber"));
    }

    @PostMapping("/internal/payouts/settlement")
    public Map<String, Object> settlement(@RequestBody Map<String, Object> b) {
        return service.settlementPayout(b);
    }
}
