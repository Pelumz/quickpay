package com.quickpay.role;

import com.quickpay.common.*;
import com.quickpay.common.events.EventHandler;
import com.quickpay.common.events.QpEvent;
import com.quickpay.common.events.Topics;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/** Team members and what each role may do (ROLE-ACCESS-SERVICE in WayaQuick). */
@Service
public class RoleService implements EventHandler, ApplicationRunner {
    public static final Map<String, List<String>> PERMISSIONS = new LinkedHashMap<>();

    static {
        PERMISSIONS.put("OWNER", List.of("Everything", "Set transaction PIN", "Close the account", "Manage team"));
        PERMISSIONS.put("ADMIN", List.of("Everything except PIN and closing the account", "Manage team", "Payouts and refunds"));
        PERMISSIONS.put("DEVELOPER", List.of("API keys, webhooks, IP allowlist", "Payment links, plans, customers, invoices", "View reports"));
        PERMISSIONS.put("VIEWER", List.of("View dashboards, transactions and settlements only"));
    }

    private final MemberRepository members;
    private final ServiceClient client;
    private final Audit audit;

    public RoleService(MemberRepository members, ServiceClient client, Audit audit) {
        this.members = members;
        this.client = client;
        this.audit = audit;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (members.count() > 0) return;
        seed("MER-100001", "owner@adafoods.demo", "Ada Okafor", "OWNER");
        seed("MER-100001", "dev@adafoods.demo", "Tunde Bello", "DEVELOPER");
        seed("MER-100002", "owner@bolustores.demo", "Bolu Adeyemi", "OWNER");
    }

    private void seed(String mid, String email, String name, String role) {
        Member m = new Member();
        m.setMerchantId(mid);
        m.setEmail(email);
        m.setName(name);
        m.setTeamRole(role);
        m.setStatus("ACTIVE");
        m.setInvitedBy("system");
        m.setCreatedAt(Instant.now());
        m.setJoinedAt(Instant.now());
        members.save(m);
    }

    @Override
    public Set<String> topics() {
        return Set.of(Topics.MERCHANT);
    }

    @Override
    @Transactional
    public void handle(QpEvent e) {
        if (!"MERCHANT_CREATED".equals(e.type())) return;
        String mid = Maps.req(e.data(), "merchantId");
        String email = Maps.req(e.data(), "email");
        if (members.findByMerchantIdAndEmailIgnoreCase(mid, email).isPresent()) return;
        seed(mid, email, Maps.str(e.data(), "ownerName"), "OWNER");
    }

    public List<Map<String, Object>> list(String merchantId) {
        return members.findByMerchantIdOrderByIdAsc(merchantId).stream().filter(m -> !"REMOVED".equals(m.getStatus())).map(RoleService::view).toList();
    }

    @Transactional
    public Map<String, Object> invite(Principal p, String merchantId, Map<String, Object> b) {
        String email = Maps.req(b, "email").toLowerCase();
        String role = Maps.req(b, "teamRole").toUpperCase();
        if (!PERMISSIONS.containsKey(role) || "OWNER".equals(role)) throw ApiException.bad("Pick ADMIN, DEVELOPER or VIEWER");
        Member existing = members.findByMerchantIdAndEmailIgnoreCase(merchantId, email).orElse(null);
        if (existing != null && "ACTIVE".equals(existing.getStatus())) throw ApiException.conflict("Already on your team");
        Map<String, Object> m = client.get("identity", "/internal/merchants/" + merchantId);
        Map<String, Object> res = client.post("auth", "/internal/users/invite", Map.of("email", email,
                "firstName", Optional.ofNullable(Maps.str(b, "firstName")).orElse(""), "lastName", Optional.ofNullable(Maps.str(b, "lastName")).orElse(""),
                "merchantId", merchantId, "teamRole", role, "businessName", m.get("businessName")));
        Member mem = existing != null ? existing : new Member();
        mem.setMerchantId(merchantId);
        mem.setEmail(email);
        mem.setName((Optional.ofNullable(Maps.str(b, "firstName")).orElse("") + " " + Optional.ofNullable(Maps.str(b, "lastName")).orElse("")).trim());
        mem.setTeamRole(role);
        mem.setStatus("INVITED");
        mem.setInvitedBy(p.email());
        mem.setInviteLink((String) res.get("inviteLink"));
        mem.setCreatedAt(Instant.now());
        members.save(mem);
        audit.log(merchantId, p, "TEAM_INVITE", email + " as " + role);
        return view(mem);
    }

    @Transactional
    public Map<String, Object> changeRole(Principal p, String merchantId, Long id, String role) {
        Member m = own(merchantId, id);
        if ("OWNER".equals(m.getTeamRole())) throw ApiException.bad("The owner's role cannot be changed");
        role = role.toUpperCase();
        if (!PERMISSIONS.containsKey(role) || "OWNER".equals(role)) throw ApiException.bad("Pick ADMIN, DEVELOPER or VIEWER");
        m.setTeamRole(role);
        client.post("auth", "/internal/users/team-role", Map.of("email", m.getEmail(), "teamRole", role));
        audit.log(merchantId, p, "TEAM_ROLE_CHANGED", m.getEmail() + " -> " + role);
        return view(m);
    }

    @Transactional
    public void remove(Principal p, String merchantId, Long id) {
        Member m = own(merchantId, id);
        if ("OWNER".equals(m.getTeamRole())) throw ApiException.bad("The owner cannot be removed");
        m.setStatus("REMOVED");
        client.post("auth", "/internal/users/team-role", Map.of("email", m.getEmail(), "status", "DISABLED"));
        audit.log(merchantId, p, "TEAM_MEMBER_REMOVED", m.getEmail());
    }

    @Transactional
    public Map<String, Object> activated(String merchantId, String email) {
        members.findByMerchantIdAndEmailIgnoreCase(merchantId, email).ifPresent(m -> {
            m.setStatus("ACTIVE");
            m.setJoinedAt(Instant.now());
            m.setInviteLink(null);
        });
        return Map.of("ok", true);
    }

    private Member own(String merchantId, Long id) {
        return members.findById(id).filter(m -> m.getMerchantId().equals(merchantId))
                .orElseThrow(() -> ApiException.notFound("Member not found"));
    }

    static Map<String, Object> view(Member m) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", m.getId());
        v.put("email", m.getEmail());
        v.put("name", m.getName());
        v.put("teamRole", m.getTeamRole());
        v.put("status", m.getStatus());
        v.put("invitedBy", m.getInvitedBy());
        v.put("inviteLink", m.getInviteLink());
        v.put("createdAt", m.getCreatedAt().toString());
        v.put("joinedAt", m.getJoinedAt() == null ? null : m.getJoinedAt().toString());
        return v;
    }
}
