package com.quickpay.role;

import com.quickpay.common.Auth;
import com.quickpay.common.Maps;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class RoleController {
    private final RoleService service;

    public RoleController(RoleService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/team/roles")
    public Map<String, List<String>> roles() {
        return RoleService.PERMISSIONS;
    }

    @GetMapping("/api/v1/team/members")
    public List<Map<String, Object>> list(HttpServletRequest r) {
        return service.list(Auth.merchantId(r));
    }

    @PostMapping("/api/v1/team/invite")
    public Map<String, Object> invite(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        return service.invite(Auth.user(r), Auth.merchantId(r), b);
    }

    @PutMapping("/api/v1/team/members/{id}/role")
    public Map<String, Object> role(HttpServletRequest r, @PathVariable Long id, @RequestBody Map<String, Object> b) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        return service.changeRole(Auth.user(r), Auth.merchantId(r), id, Maps.req(b, "teamRole"));
    }

    @DeleteMapping("/api/v1/team/members/{id}")
    public Map<String, Object> remove(HttpServletRequest r, @PathVariable Long id) {
        Auth.requireTeamRole(r, "OWNER", "ADMIN");
        service.remove(Auth.user(r), Auth.merchantId(r), id);
        return Map.of("removed", true);
    }

    @PostMapping("/internal/members/activated")
    public Map<String, Object> activated(@RequestBody Map<String, Object> b) {
        return service.activated(Maps.req(b, "merchantId"), Maps.req(b, "email"));
    }
}
