package com.quickpay.invoicing;

import com.quickpay.common.Auth;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class InvoiceController {
    private final InvoiceService service;

    public InvoiceController(InvoiceService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/invoices")
    public List<Map<String, Object>> list(HttpServletRequest r) {
        return service.list(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/invoices")
    public Map<String, Object> create(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN", "DEVELOPER");
        return service.create(Auth.user(r), Auth.merchantId(r), b);
    }

    @GetMapping("/api/v1/invoices/{ref}")
    public Map<String, Object> one(HttpServletRequest r, @PathVariable String ref) {
        return service.view(service.own(Auth.merchantId(r), ref));
    }

    @PostMapping("/api/v1/invoices/{ref}/send")
    public Map<String, Object> send(HttpServletRequest r, @PathVariable String ref) {
        return service.send(Auth.user(r), Auth.merchantId(r), ref);
    }

    @PostMapping("/api/v1/invoices/{ref}/cancel")
    public Map<String, Object> cancel(HttpServletRequest r, @PathVariable String ref) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        return service.cancel(Auth.user(r), Auth.merchantId(r), ref);
    }

    @GetMapping("/api/v1/public/invoices/{ref}")
    public Map<String, Object> pub(@PathVariable String ref) {
        Map<String, Object> v = service.view(service.get(ref));
        v.remove("customerId");
        return v;
    }

    @GetMapping("/internal/invoices/{ref}")
    public Map<String, Object> internal(@PathVariable String ref) {
        return service.view(service.get(ref));
    }
}
