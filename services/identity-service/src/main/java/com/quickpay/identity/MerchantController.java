package com.quickpay.identity;

import com.quickpay.common.Auth;
import com.quickpay.common.Maps;
import com.quickpay.common.Principal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class MerchantController {
    private static final String[] MANAGERS = {"OWNER", "ADMIN"};
    private final MerchantService merchants;
    private final CatalogService catalog;

    public MerchantController(MerchantService merchants, CatalogService catalog) {
        this.merchants = merchants;
        this.catalog = catalog;
    }

    @GetMapping("/api/v1/merchant/profile")
    public Map<String, Object> profile(HttpServletRequest r) {
        return merchants.profile(Auth.merchantId(r));
    }

    @PutMapping("/api/v1/merchant/profile")
    public Map<String, Object> update(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, MANAGERS);
        return merchants.updateProfile(Auth.user(r), Auth.merchantId(r), b);
    }

    @PostMapping("/api/v1/merchant/kyc")
    public Map<String, Object> kyc(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, MANAGERS);
        return merchants.submitKyc(Auth.user(r), Auth.merchantId(r), b);
    }

    @GetMapping("/api/v1/merchant/settlement-accounts")
    public List<Map<String, Object>> accounts(HttpServletRequest r) {
        return merchants.listAccounts(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/merchant/settlement-accounts")
    public Map<String, Object> addAccount(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, MANAGERS);
        return merchants.addAccount(Auth.user(r), Auth.merchantId(r), b);
    }

    @PostMapping("/api/v1/merchant/settlement-accounts/{id}/primary")
    public List<Map<String, Object>> primary(HttpServletRequest r, @PathVariable Long id) {
        Auth.requireTeamRole(r, MANAGERS);
        return merchants.makePrimary(Auth.user(r), Auth.merchantId(r), id);
    }

    @DeleteMapping("/api/v1/merchant/settlement-accounts/{id}")
    public Map<String, Object> deleteAccount(HttpServletRequest r, @PathVariable Long id) {
        Auth.requireTeamRole(r, MANAGERS);
        merchants.deleteAccount(Auth.user(r), Auth.merchantId(r), id);
        return Map.of("deleted", true);
    }

    @GetMapping("/api/v1/merchant/api-keys")
    public List<Map<String, Object>> keys(HttpServletRequest r) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return merchants.listKeys(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/merchant/api-keys/regenerate")
    public Map<String, Object> regen(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return merchants.regenerate(Auth.user(r), Auth.merchantId(r), Maps.req(b, "mode").toUpperCase());
    }

    @PutMapping("/api/v1/merchant/webhooks")
    public Map<String, Object> webhooks(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return merchants.updateWebhooks(Auth.user(r), Auth.merchantId(r), b);
    }

    @PutMapping("/api/v1/merchant/ip-allowlist")
    public Map<String, Object> ips(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return merchants.updateIps(Auth.user(r), Auth.merchantId(r), b);
    }

    @PutMapping("/api/v1/merchant/payment-options")
    public Map<String, Object> channels(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, MANAGERS);
        return merchants.updateChannels(Auth.user(r), Auth.merchantId(r), b);
    }

    @GetMapping("/api/v1/merchant/referral")
    public Map<String, Object> referral(HttpServletRequest r) {
        return merchants.referral(Auth.merchantId(r));
    }

    @GetMapping("/api/v1/customers")
    public List<Map<String, Object>> customers(HttpServletRequest r) {
        return catalog.listCustomers(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/customers")
    public Map<String, Object> createCustomer(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return catalog.createCustomer(Auth.user(r), Auth.merchantId(r), b);
    }

    @GetMapping("/api/v1/customers/{id}")
    public Map<String, Object> customer(HttpServletRequest r, @PathVariable String id) {
        return catalog.customer(Auth.merchantId(r), id);
    }

    @PutMapping("/api/v1/customers/{id}")
    public Map<String, Object> updateCustomer(HttpServletRequest r, @PathVariable String id, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return catalog.updateCustomer(Auth.user(r), Auth.merchantId(r), id, b);
    }

    @GetMapping("/api/v1/plans")
    public List<Map<String, Object>> plans(HttpServletRequest r) {
        return catalog.listPlans(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/plans")
    public Map<String, Object> createPlan(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return catalog.createPlan(Auth.user(r), Auth.merchantId(r), b);
    }

    @PostMapping("/api/v1/plans/{id}/status")
    public Map<String, Object> planStatus(HttpServletRequest r, @PathVariable String id, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return catalog.setPlanStatus(Auth.user(r), Auth.merchantId(r), id, Maps.req(b, "status").toUpperCase());
    }

    @GetMapping("/api/v1/payment-links")
    public List<Map<String, Object>> links(HttpServletRequest r) {
        return catalog.listLinks(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/payment-links")
    public Map<String, Object> createLink(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return catalog.createLink(Auth.user(r), Auth.merchantId(r), b);
    }

    @PostMapping("/api/v1/payment-links/{code}/status")
    public Map<String, Object> linkStatus(HttpServletRequest r, @PathVariable String code, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return catalog.setLinkStatus(Auth.user(r), Auth.merchantId(r), code, Maps.req(b, "status").toUpperCase());
    }

    @GetMapping("/api/v1/subscriptions")
    public List<Map<String, Object>> subs(HttpServletRequest r) {
        return catalog.listSubscriptions(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/subscriptions/{id}/cancel")
    public Map<String, Object> cancel(HttpServletRequest r, @PathVariable String id) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        return catalog.cancelSubscription(Auth.user(r), Auth.merchantId(r), id);
    }

    @GetMapping("/api/v1/checkout/links/{code}")
    public Map<String, Object> publicLink(@PathVariable String code) {
        return catalog.publicLink(code);
    }

    @GetMapping("/api/v1/admin/merchants")
    public List<Map<String, Object>> all(HttpServletRequest r) {
        Auth.admin(r);
        return merchants.all();
    }

    @GetMapping("/api/v1/admin/merchants/{id}")
    public Map<String, Object> one(HttpServletRequest r, @PathVariable String id) {
        Auth.admin(r);
        return merchants.profile(id);
    }

    @PostMapping("/api/v1/admin/merchants/{id}/kyc/{decision}")
    public Map<String, Object> review(HttpServletRequest r, @PathVariable String id, @PathVariable String decision,
                                      @RequestBody(required = false) Map<String, Object> b) {
        Principal admin = Auth.admin(r);
        return merchants.reviewKyc(admin, id, "approve".equals(decision), b == null ? null : Maps.str(b, "note"));
    }

    @PostMapping("/api/v1/admin/merchants/{id}/status")
    public Map<String, Object> status(HttpServletRequest r, @PathVariable String id, @RequestBody Map<String, Object> b) {
        Auth.admin(r);
        return merchants.setStatus(id, Maps.req(b, "status").toUpperCase());
    }
}
