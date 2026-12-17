package com.quickpay.auth;

import com.quickpay.common.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuthService {
    private final UserAccountRepository users;
    private final OtpCodeRepository otps;
    private final ServiceClient client;
    private final Jwt jwt;
    private final Notify notify;
    private final Audit audit;
    private final String demoOtp;
    private final String merchantWebUrl;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);

    public AuthService(UserAccountRepository users, OtpCodeRepository otps, ServiceClient client, Jwt jwt, Notify notify,
                       Audit audit, @Value("${QP_DEMO_OTP:246810}") String demoOtp,
                       @Value("${QP_MERCHANT_WEB_URL:http://localhost:5180}") String merchantWebUrl) {
        this.users = users;
        this.otps = otps;
        this.client = client;
        this.jwt = jwt;
        this.notify = notify;
        this.audit = audit;
        this.demoOtp = demoOtp;
        this.merchantWebUrl = merchantWebUrl;
    }

    public String hash(String raw) {
        return encoder.encode(raw);
    }

    @Transactional
    public Map<String, Object> signup(Map<String, Object> b) {
        String email = Maps.req(b, "email").toLowerCase();
        String password = Maps.req(b, "password");
        if (password.length() < 8) throw ApiException.bad("Password must be at least 8 characters");
        if (users.findByEmailIgnoreCase(email).isPresent()) throw ApiException.conflict("An account with this email already exists");
        UserAccount u = new UserAccount();
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(password));
        u.setFirstName(Maps.req(b, "firstName"));
        u.setLastName(Maps.req(b, "lastName"));
        u.setPhone(Maps.req(b, "phone"));
        u.setRole("MERCHANT");
        u.setTeamRole("OWNER");
        u.setStatus("PENDING_VERIFICATION");
        u.setCreatedAt(Instant.now());
        users.save(u);
        Map<String, Object> req = new HashMap<>();
        req.put("ownerUserId", u.getId());
        req.put("businessName", Maps.req(b, "businessName"));
        req.put("businessType", Maps.str(b, "businessType"));
        req.put("email", email);
        req.put("phone", u.getPhone());
        req.put("firstName", u.getFirstName());
        req.put("lastName", u.getLastName());
        req.put("referralCode", Maps.str(b, "referralCode"));
        Map<String, Object> merchant = client.post("identity", "/internal/merchants", req);
        u.setMerchantId((String) merchant.get("merchantId"));
        users.save(u);
        sendOtp(u, "SIGNUP");
        audit.log(u.getMerchantId(), new Principal(u.getId(), email, u.fullName(), "MERCHANT", u.getMerchantId(), "OWNER"),
                "SIGN_UP", "Merchant account created for " + req.get("businessName"));
        return Map.of("email", email, "merchantId", u.getMerchantId(), "requiresOtp", true,
                "message", "We sent a 6-digit code to " + email);
    }

    @Transactional
    public Map<String, Object> verifyEmail(String email, String code) {
        UserAccount u = users.findByEmailIgnoreCase(email).orElseThrow(() -> ApiException.notFound("Account not found"));
        checkOtp(u, "SIGNUP", code);
        u.setStatus("ACTIVE");
        notify.email(u.getMerchantId(), u.getEmail(), "WELCOME", "Welcome to QuickPay",
                "Hi " + u.getFirstName() + ", your QuickPay merchant account is ready. Complete KYC to go live.");
        return session(u);
    }

    @Transactional
    public Map<String, Object> login(String email, String password) {
        UserAccount u = users.findByEmailIgnoreCase(email).orElseThrow(() -> ApiException.unauthorized("Wrong email or password"));
        if (u.getPasswordHash() == null || !encoder.matches(password, u.getPasswordHash()))
            throw ApiException.unauthorized("Wrong email or password");
        switch (u.getStatus()) {
            case "DISABLED", "CLOSED" -> throw ApiException.forbidden("This account is closed or disabled");
            case "PENDING_VERIFICATION" -> {
                sendOtp(u, "SIGNUP");
                return Map.of("requiresOtp", true, "purpose", "SIGNUP", "email", u.getEmail(),
                        "message", "Verify your email first. We sent a new code.");
            }
            default -> {
            }
        }
        sendOtp(u, "LOGIN");
        return Map.of("requiresOtp", true, "purpose", "LOGIN", "email", u.getEmail(),
                "message", "Enter the 6-digit code sent to your email");
    }

    @Transactional
    public Map<String, Object> verifyLogin(String email, String code) {
        UserAccount u = users.findByEmailIgnoreCase(email).orElseThrow(() -> ApiException.unauthorized("Account not found"));
        checkOtp(u, "LOGIN", code);
        u.setLastLoginAt(Instant.now());
        audit.log(u.getMerchantId(), principal(u), "LOGIN", "Signed in");
        return session(u);
    }

    @Transactional
    public Map<String, Object> resend(String email, String purpose) {
        UserAccount u = users.findByEmailIgnoreCase(email).orElseThrow(() -> ApiException.notFound("Account not found"));
        sendOtp(u, purpose == null ? "LOGIN" : purpose);
        return Map.of("message", "Code sent");
    }

    @Transactional
    public Map<String, Object> forgot(String email) {
        users.findByEmailIgnoreCase(email).ifPresent(u -> sendOtp(u, "RESET"));
        return Map.of("message", "If the email exists, a reset code has been sent");
    }

    @Transactional
    public Map<String, Object> reset(String email, String code, String newPassword) {
        UserAccount u = users.findByEmailIgnoreCase(email).orElseThrow(() -> ApiException.notFound("Account not found"));
        checkOtp(u, "RESET", code);
        if (newPassword == null || newPassword.length() < 8) throw ApiException.bad("Password must be at least 8 characters");
        u.setPasswordHash(encoder.encode(newPassword));
        audit.log(u.getMerchantId(), principal(u), "PASSWORD_RESET", "Password was reset");
        return Map.of("message", "Password changed. Please sign in.");
    }

    @Transactional
    public Map<String, Object> changePassword(Principal p, String current, String next) {
        UserAccount u = users.findById(p.userId()).orElseThrow();
        if (!encoder.matches(current, u.getPasswordHash())) throw ApiException.bad("Current password is wrong");
        if (next == null || next.length() < 8) throw ApiException.bad("Password must be at least 8 characters");
        u.setPasswordHash(encoder.encode(next));
        audit.log(u.getMerchantId(), p, "PASSWORD_CHANGED", "Password changed");
        return Map.of("message", "Password changed");
    }

    @Transactional
    public Map<String, Object> requestClosure(Principal p, String reason) {
        UserAccount u = users.findById(p.userId()).orElseThrow();
        if (!"OWNER".equals(u.getTeamRole())) throw ApiException.forbidden("Only the business owner can close the account");
        u.setStatus("CLOSURE_PENDING");
        u.setClosureReason(reason);
        u.setClosureRequestedAt(Instant.now());
        audit.log(u.getMerchantId(), p, "ACCOUNT_CLOSURE_REQUESTED", reason == null ? "" : reason);
        notify.email(u.getMerchantId(), u.getEmail(), "CLOSURE_REQUESTED", "We received your account closure request",
                "Our team will review it. Settlements in progress will finish first.");
        return Map.of("status", "CLOSURE_PENDING", "message", "Closure request sent to QuickPay for review");
    }

    public Map<String, Object> closureStatus(Principal p) {
        UserAccount u = users.findById(p.userId()).orElseThrow();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", u.getStatus());
        m.put("reason", u.getClosureReason());
        m.put("requestedAt", u.getClosureRequestedAt() == null ? null : u.getClosureRequestedAt().toString());
        return m;
    }

    @Transactional
    public Map<String, Object> decideClosure(Principal admin, Long id, boolean approve) {
        UserAccount u = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
        if (!"CLOSURE_PENDING".equals(u.getStatus())) throw ApiException.bad("No pending closure");
        u.setStatus(approve ? "CLOSED" : "ACTIVE");
        if (approve) client.post("identity", "/internal/merchants/" + u.getMerchantId() + "/status", Map.of("status", "CLOSED"));
        audit.log(u.getMerchantId(), admin, approve ? "ACCOUNT_CLOSED" : "ACCOUNT_CLOSURE_REJECTED", u.getEmail());
        notify.email(u.getMerchantId(), u.getEmail(), "CLOSURE_DECISION", "Account closure " + (approve ? "approved" : "declined"),
                approve ? "Your QuickPay account is now closed." : "Your account stays open. Contact support for details.");
        return Map.of("status", u.getStatus());
    }

    @Transactional
    public Map<String, Object> invite(Map<String, Object> b) {
        String email = Maps.req(b, "email").toLowerCase();
        UserAccount u = users.findByEmailIgnoreCase(email).orElse(null);
        if (u != null && !"INVITED".equals(u.getStatus())) throw ApiException.conflict("This email already has a QuickPay account");
        if (u == null) {
            u = new UserAccount();
            u.setEmail(email);
            u.setCreatedAt(Instant.now());
        }
        u.setFirstName(Maps.str(b, "firstName"));
        u.setLastName(Maps.str(b, "lastName"));
        u.setRole("MERCHANT");
        u.setMerchantId(Maps.req(b, "merchantId"));
        u.setTeamRole(Maps.req(b, "teamRole"));
        u.setStatus("INVITED");
        u.setInviteToken(Refs.hex(16));
        users.save(u);
        String link = merchantWebUrl + "/accept-invite?token=" + u.getInviteToken();
        notify.email(u.getMerchantId(), email, "TEAM_INVITE", "You have been invited to " + Maps.str(b, "businessName") + " on QuickPay",
                "Accept your invite and set a password: " + link);
        return Map.of("userId", u.getId(), "inviteLink", link, "status", "INVITED");
    }

    @Transactional
    public Map<String, Object> acceptInvite(String token, String password, String firstName, String lastName) {
        UserAccount u = users.findByInviteToken(token).orElseThrow(() -> ApiException.notFound("Invite link is invalid or used"));
        if (password == null || password.length() < 8) throw ApiException.bad("Password must be at least 8 characters");
        u.setPasswordHash(encoder.encode(password));
        if (firstName != null && !firstName.isBlank()) u.setFirstName(firstName);
        if (lastName != null && !lastName.isBlank()) u.setLastName(lastName);
        u.setStatus("ACTIVE");
        u.setInviteToken(null);
        client.post("role", "/internal/members/activated", Map.of("email", u.getEmail(), "merchantId", u.getMerchantId()));
        audit.log(u.getMerchantId(), principal(u), "INVITE_ACCEPTED", u.getEmail() + " joined as " + u.getTeamRole());
        return session(u);
    }

    @Transactional
    public Map<String, Object> setTeamRole(String email, String teamRole, String status) {
        UserAccount u = users.findByEmailIgnoreCase(email).orElseThrow(() -> ApiException.notFound("User not found"));
        if (teamRole != null) u.setTeamRole(teamRole);
        if (status != null) u.setStatus(status);
        return Map.of("email", u.getEmail(), "teamRole", u.getTeamRole(), "status", u.getStatus());
    }

    public Map<String, Object> me(Principal p) {
        UserAccount u = users.findById(p.userId()).orElseThrow(() -> ApiException.unauthorized("Please sign in again"));
        return view(u);
    }

    public List<Map<String, Object>> all() {
        return users.findAllByOrderByIdDesc().stream().map(this::view).toList();
    }

    public List<Map<String, Object>> closures() {
        return users.findByStatus("CLOSURE_PENDING").stream().map(this::view).toList();
    }

    private void sendOtp(UserAccount u, String purpose) {
        OtpCode o = new OtpCode();
        o.setEmail(u.getEmail());
        o.setPurpose(purpose);
        o.setCode(demoOtp != null && !demoOtp.isBlank() ? demoOtp : Refs.digits(6));
        o.setExpiresAt(Instant.now().plusSeconds(600));
        otps.save(o);
        String what = switch (purpose) {
            case "SIGNUP" -> "verify your email";
            case "RESET" -> "reset your password";
            default -> "sign in";
        };
        notify.email(u.getMerchantId(), u.getEmail(), "OTP_" + purpose, "Your QuickPay code",
                "Use " + o.getCode() + " to " + what + ". It expires in 10 minutes.");
    }

    private void checkOtp(UserAccount u, String purpose, String code) {
        OtpCode o = otps.findFirstByEmailIgnoreCaseAndPurposeAndUsedFalseOrderByIdDesc(u.getEmail(), purpose)
                .orElseThrow(() -> ApiException.bad("No code requested. Ask for a new code."));
        if (o.getExpiresAt().isBefore(Instant.now())) throw ApiException.bad("Code expired. Ask for a new code.");
        if (o.getAttempts() >= 5) throw ApiException.bad("Too many tries. Ask for a new code.");
        if (!o.getCode().equals(code)) {
            o.setAttempts(o.getAttempts() + 1);
            otps.save(o);
            throw ApiException.bad("Wrong code");
        }
        o.setUsed(true);
    }

    private Principal principal(UserAccount u) {
        return new Principal(u.getId(), u.getEmail(), u.fullName(), u.getRole(), u.getMerchantId(), u.getTeamRole());
    }

    private Map<String, Object> session(UserAccount u) {
        return Map.of("accessToken", jwt.sign(principal(u), 12 * 3600), "expiresIn", 12 * 3600, "user", view(u));
    }

    private Map<String, Object> view(UserAccount u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("email", u.getEmail());
        m.put("firstName", u.getFirstName());
        m.put("lastName", u.getLastName());
        m.put("name", u.fullName());
        m.put("phone", u.getPhone());
        m.put("role", u.getRole());
        m.put("merchantId", u.getMerchantId());
        m.put("teamRole", u.getTeamRole());
        m.put("status", u.getStatus());
        m.put("closureReason", u.getClosureReason());
        m.put("lastLoginAt", u.getLastLoginAt() == null ? null : u.getLastLoginAt().toString());
        m.put("createdAt", u.getCreatedAt() == null ? null : u.getCreatedAt().toString());
        return m;
    }
}
