package com.quickpay.va;

import com.quickpay.common.Auth;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class WalletController implements ApplicationRunner {
    private final WalletService wallets;
    private final WalletRepository repo;

    public WalletController(WalletService wallets, WalletRepository repo) {
        this.wallets = wallets;
        this.repo = repo;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repo.count() > 0) return;
        wallets.open("MER-100001", "Ada Foods Ltd", "COLLECTION", "9900000001");
        wallets.open("MER-100001", "Ada Foods Ltd", "REFERRAL", "9800000001");
        wallets.open("MER-100002", "Bolu Stores", "COLLECTION", "9900000002");
        wallets.open("MER-100002", "Bolu Stores", "REFERRAL", "9800000002");
    }

    @GetMapping("/api/v1/wallets")
    public Map<String, Object> mine(HttpServletRequest r) {
        return wallets.overview(Auth.merchantId(r));
    }

    @GetMapping("/api/v1/wallets/entries")
    public List<Map<String, Object>> entries(HttpServletRequest r) {
        return wallets.entries(Auth.merchantId(r));
    }

    @GetMapping("/api/v1/admin/wallets")
    public List<Map<String, Object>> all(HttpServletRequest r) {
        Auth.admin(r);
        return wallets.allWallets();
    }

    @GetMapping("/api/v1/admin/payout-queue")
    public List<Map<String, Object>> queue(HttpServletRequest r) {
        Auth.admin(r);
        return wallets.queueView();
    }

    @PostMapping("/api/v1/admin/payout-queue/run-t1-batch")
    public Map<String, Object> run(HttpServletRequest r) {
        return wallets.runBatch(Auth.admin(r));
    }

    @PostMapping("/internal/wallets/settle")
    public Map<String, Object> settle(@RequestBody Map<String, Object> b) {
        return wallets.settle(b);
    }

    @PostMapping("/internal/wallets/refund")
    public Map<String, Object> refund(@RequestBody Map<String, Object> b) {
        return wallets.refund(b);
    }

    @PostMapping("/internal/wallets/referral-credit")
    public Map<String, Object> referral(@RequestBody Map<String, Object> b) {
        return wallets.referralCredit(b);
    }

    @PostMapping("/internal/wallets/debit")
    public Map<String, Object> debit(@RequestBody Map<String, Object> b) {
        return wallets.debit(b);
    }

    @PostMapping("/internal/wallets/credit-back")
    public Map<String, Object> creditBack(@RequestBody Map<String, Object> b) {
        return wallets.creditBack(b);
    }

    @GetMapping("/internal/wallets/{merchantId}")
    public Map<String, Object> overview(@PathVariable String merchantId) {
        return wallets.overview(merchantId);
    }

    @GetMapping("/internal/accounts/{accountNumber}")
    public Map<String, Object> lookup(@PathVariable String accountNumber) {
        return wallets.lookup(accountNumber);
    }
}
