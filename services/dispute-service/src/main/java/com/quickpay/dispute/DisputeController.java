package com.quickpay.dispute;

import com.quickpay.common.Auth;
import com.quickpay.common.Maps;
import com.quickpay.common.Principal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class DisputeController {
    private final DisputeService service;

    public DisputeController(DisputeService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/disputes")
    public List<Map<String, Object>> list(HttpServletRequest r) {
        return service.list(Auth.merchantId(r));
    }

    @GetMapping("/api/v1/disputes/{ref}")
    public Map<String, Object> one(HttpServletRequest r, @PathVariable String ref) {
        return service.one(Auth.merchantId(r), ref);
    }

    @PostMapping("/api/v1/disputes/{ref}/respond")
    public Map<String, Object> respond(HttpServletRequest r, @PathVariable String ref, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        return service.respond(Auth.user(r), Auth.merchantId(r), ref, b);
    }

    @PostMapping("/api/v1/public/disputes")
    public Map<String, Object> customer(@RequestBody Map<String, Object> b) {
        return service.raise(null, b, true);
    }

    @GetMapping("/api/v1/support/tickets")
    public List<Map<String, Object>> tickets(HttpServletRequest r) {
        return service.tickets(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/support/tickets")
    public Map<String, Object> open(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        return service.openTicket(Auth.user(r), Auth.merchantId(r), b);
    }

    @PostMapping("/api/v1/support/tickets/{ref}/reply")
    public Map<String, Object> reply(HttpServletRequest r, @PathVariable String ref, @RequestBody Map<String, Object> b) {
        Principal p = Auth.user(r);
        return service.reply(p, p.isAdmin() ? null : p.merchantId(), ref, Maps.str(b, "message"), Maps.str(b, "status"));
    }

    @GetMapping("/api/v1/admin/disputes")
    public List<Map<String, Object>> all(HttpServletRequest r) {
        Auth.admin(r);
        return service.list(null);
    }

    @GetMapping("/api/v1/admin/disputes/{ref}")
    public Map<String, Object> adminOne(HttpServletRequest r, @PathVariable String ref) {
        Auth.admin(r);
        return service.one(null, ref);
    }

    @PostMapping("/api/v1/admin/disputes")
    public Map<String, Object> raise(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Principal admin = Auth.admin(r);
        return service.raise(admin, b, false);
    }

    @PostMapping("/api/v1/admin/disputes/{ref}/resolve")
    public Map<String, Object> resolve(HttpServletRequest r, @PathVariable String ref, @RequestBody Map<String, Object> b) {
        return service.resolve(Auth.admin(r), ref, Maps.req(b, "winner"), Maps.str(b, "note"));
    }

    @GetMapping("/api/v1/admin/support/tickets")
    public List<Map<String, Object>> allTickets(HttpServletRequest r) {
        Auth.admin(r);
        return service.tickets(null);
    }
}
