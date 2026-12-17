package com.quickpay.notification;

import com.quickpay.common.Auth;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/notifications")
    public Map<String, Object> inbox(HttpServletRequest r) {
        return service.inbox(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/notifications/{id}/read")
    public Map<String, Object> read(HttpServletRequest r, @PathVariable Long id) {
        service.markRead(Auth.merchantId(r), id);
        return Map.of("ok", true);
    }

    @PostMapping("/api/v1/notifications/read-all")
    public Map<String, Object> readAll(HttpServletRequest r) {
        service.markAllRead(Auth.merchantId(r));
        return Map.of("ok", true);
    }

    @GetMapping("/api/v1/notifications/outbox")
    public List<Map<String, Object>> outbox(HttpServletRequest r) {
        return service.outbox(Auth.merchantId(r));
    }

    @GetMapping("/api/v1/admin/notifications")
    public List<Map<String, Object>> all(HttpServletRequest r, @RequestParam(required = false) String to) {
        Auth.admin(r);
        return service.all(to);
    }

    /** Demo mailbox: lets the presenter read the OTP that was "emailed" to a demo address. */
    @GetMapping("/api/v1/sandbox/mailbox")
    public List<Map<String, Object>> mailbox(@RequestParam String to) {
        if (!to.toLowerCase().endsWith(".demo") && !to.toLowerCase().endsWith("@example.com"))
            throw com.quickpay.common.ApiException.forbidden("Sandbox mailbox only shows demo addresses");
        return service.all(to);
    }
}
