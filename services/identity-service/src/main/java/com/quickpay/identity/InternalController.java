package com.quickpay.identity;

import com.quickpay.common.Maps;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Called only by other QuickPay services (internal token). */
@RestController
@RequestMapping("/internal")
public class InternalController {
    private final MerchantService merchants;
    private final CatalogService catalog;

    public InternalController(MerchantService merchants, CatalogService catalog) {
        this.merchants = merchants;
        this.catalog = catalog;
    }

    @PostMapping("/merchants")
    public Map<String, Object> create(@RequestBody Map<String, Object> b) {
        return merchants.create(b);
    }

    @GetMapping("/merchants")
    public List<Map<String, Object>> all() {
        return merchants.all();
    }

    @GetMapping("/merchants/{id}")
    public Map<String, Object> one(@PathVariable String id) {
        return merchants.internalView(id);
    }

    @PostMapping("/merchants/{id}/status")
    public Map<String, Object> status(@PathVariable String id, @RequestBody Map<String, Object> b) {
        return merchants.setStatus(id, Maps.req(b, "status"));
    }

    @PostMapping("/keys/verify")
    public Map<String, Object> verify(@RequestBody Map<String, Object> b) {
        return merchants.verifyKey(Maps.req(b, "key"));
    }

    @GetMapping("/links/{code}")
    public Map<String, Object> link(@PathVariable String code) {
        return catalog.publicLink(code);
    }

    @PostMapping("/links/{code}/paid")
    public Map<String, Object> paid(@PathVariable String code, @RequestBody Map<String, Object> b) {
        return catalog.linkPaid(code, Maps.lng(b, "amount", 0));
    }

    @PostMapping("/customers/upsert")
    public Map<String, Object> upsert(@RequestBody Map<String, Object> b) {
        return catalog.upsertCustomer(b);
    }

    @PostMapping("/subscriptions")
    public Map<String, Object> sub(@RequestBody Map<String, Object> b) {
        return catalog.createSubscription(b);
    }

    @GetMapping("/subscriptions/due")
    public List<Map<String, Object>> due() {
        return catalog.dueSubscriptions();
    }

    @GetMapping("/subscriptions/{id}")
    public Map<String, Object> subOne(@PathVariable String id) {
        return catalog.subscription(id);
    }

    @PostMapping("/subscriptions/{id}/charged")
    public Map<String, Object> charged(@PathVariable String id, @RequestBody Map<String, Object> b) {
        return catalog.charged(id, Maps.bool(b, "success"));
    }

    @PostMapping("/subscriptions/{id}/make-due")
    public Map<String, Object> makeDue(@PathVariable String id, @RequestBody(required = false) Map<String, Object> b) {
        return catalog.makeDue(b == null ? null : Maps.str(b, "merchantId"), id);
    }
}
