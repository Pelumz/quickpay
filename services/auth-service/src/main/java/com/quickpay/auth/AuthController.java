package com.quickpay.auth;

import com.quickpay.common.Auth;
import com.quickpay.common.Maps;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/api/v1/auth/signup")
    public Map<String, Object> signup(@RequestBody Map<String, Object> b) {
        return auth.signup(b);
    }

    @PostMapping("/api/v1/auth/verify-email")
    public Map<String, Object> verifyEmail(@RequestBody Map<String, Object> b) {
        return auth.verifyEmail(Maps.req(b, "email"), Maps.req(b, "otp"));
    }

    @PostMapping("/api/v1/auth/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> b) {
        return auth.login(Maps.req(b, "email"), Maps.req(b, "password"));
    }

    @PostMapping("/api/v1/auth/verify-otp")
    public Map<String, Object> verifyOtp(@RequestBody Map<String, Object> b) {
        return auth.verifyLogin(Maps.req(b, "email"), Maps.req(b, "otp"));
    }

    @PostMapping("/api/v1/auth/resend-otp")
    public Map<String, Object> resend(@RequestBody Map<String, Object> b) {
        return auth.resend(Maps.req(b, "email"), Maps.str(b, "purpose"));
    }

    @PostMapping("/api/v1/auth/forgot-password")
    public Map<String, Object> forgot(@RequestBody Map<String, Object> b) {
        return auth.forgot(Maps.req(b, "email"));
    }

    @PostMapping("/api/v1/auth/reset-password")
    public Map<String, Object> reset(@RequestBody Map<String, Object> b) {
        return auth.reset(Maps.req(b, "email"), Maps.req(b, "otp"), Maps.req(b, "newPassword"));
    }

    @PostMapping("/api/v1/auth/accept-invite")
    public Map<String, Object> accept(@RequestBody Map<String, Object> b) {
        return auth.acceptInvite(Maps.req(b, "token"), Maps.req(b, "password"), Maps.str(b, "firstName"), Maps.str(b, "lastName"));
    }

    @GetMapping("/api/v1/auth/me")
    public Map<String, Object> me(HttpServletRequest req) {
        return auth.me(Auth.user(req));
    }

    @PostMapping("/api/v1/auth/change-password")
    public Map<String, Object> change(HttpServletRequest req, @RequestBody Map<String, Object> b) {
        return auth.changePassword(Auth.user(req), Maps.req(b, "currentPassword"), Maps.req(b, "newPassword"));
    }

    @PostMapping("/api/v1/auth/account-closure")
    public Map<String, Object> close(HttpServletRequest req, @RequestBody Map<String, Object> b) {
        return auth.requestClosure(Auth.user(req), Maps.str(b, "reason"));
    }

    @GetMapping("/api/v1/auth/account-closure")
    public Map<String, Object> closeStatus(HttpServletRequest req) {
        return auth.closureStatus(Auth.user(req));
    }

    @GetMapping("/api/v1/admin/users")
    public List<Map<String, Object>> users(HttpServletRequest req) {
        Auth.admin(req);
        return auth.all();
    }

    @GetMapping("/api/v1/admin/account-closures")
    public List<Map<String, Object>> closures(HttpServletRequest req) {
        Auth.admin(req);
        return auth.closures();
    }

    @PostMapping("/api/v1/admin/account-closures/{id}/{decision}")
    public Map<String, Object> decide(HttpServletRequest req, @PathVariable Long id, @PathVariable String decision) {
        return auth.decideClosure(Auth.admin(req), id, "approve".equals(decision));
    }

    @PostMapping("/internal/users/invite")
    public Map<String, Object> invite(@RequestBody Map<String, Object> b) {
        return auth.invite(b);
    }

    @PostMapping("/internal/users/team-role")
    public Map<String, Object> teamRole(@RequestBody Map<String, Object> b) {
        return auth.setTeamRole(Maps.req(b, "email"), Maps.str(b, "teamRole"), Maps.str(b, "status"));
    }
}
