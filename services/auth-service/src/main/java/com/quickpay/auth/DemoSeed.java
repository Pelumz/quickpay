package com.quickpay.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Fixed demo people. The same merchant ids are seeded in identity, virtual-account and role-access. */
@Component
public class DemoSeed implements ApplicationRunner {
    private final UserAccountRepository users;
    private final AuthService auth;
    private final String password;

    public DemoSeed(UserAccountRepository users, AuthService auth, @Value("${QP_DEMO_PASSWORD:QuickPay123!}") String password) {
        this.users = users;
        this.auth = auth;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        add("admin@quickpay.demo", "Ops", "Admin", "08030000001", "ADMIN", null, null);
        add("owner@adafoods.demo", "Ada", "Okafor", "08030000002", "MERCHANT", "MER-100001", "OWNER");
        add("owner@bolustores.demo", "Bolu", "Adeyemi", "08030000003", "MERCHANT", "MER-100002", "OWNER");
        add("dev@adafoods.demo", "Tunde", "Bello", "08030000004", "MERCHANT", "MER-100001", "DEVELOPER");
    }

    private void add(String email, String first, String last, String phone, String role, String mid, String team) {
        UserAccount u = new UserAccount();
        u.setEmail(email);
        u.setFirstName(first);
        u.setLastName(last);
        u.setPhone(phone);
        u.setRole(role);
        u.setMerchantId(mid);
        u.setTeamRole(team);
        u.setStatus("ACTIVE");
        u.setPasswordHash(auth.hash(password));
        u.setCreatedAt(Instant.now());
        users.save(u);
    }
}
