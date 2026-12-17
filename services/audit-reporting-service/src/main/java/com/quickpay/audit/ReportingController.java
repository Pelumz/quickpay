package com.quickpay.audit;

import com.quickpay.common.Auth;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class ReportingController {
    private final ReportingService service;

    public ReportingController(ReportingService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/activity-logs")
    public List<Map<String, Object>> mine(HttpServletRequest r) {
        return service.merchantLogs(Auth.merchantId(r));
    }

    @GetMapping("/api/v1/reports/transactions.csv")
    public ResponseEntity<String> csv(HttpServletRequest r) {
        return file(service.transactionsCsv(Auth.merchantId(r)), "transactions.csv");
    }

    @GetMapping("/api/v1/admin/activity-logs")
    public List<Map<String, Object>> all(HttpServletRequest r, @RequestParam(required = false) String merchantId) {
        Auth.admin(r);
        return service.allLogs(merchantId);
    }

    @GetMapping("/api/v1/admin/dashboard")
    public Map<String, Object> dashboard(HttpServletRequest r) {
        Auth.admin(r);
        return service.dashboard();
    }

    @GetMapping("/api/v1/admin/reports/transactions.csv")
    public ResponseEntity<String> adminCsv(HttpServletRequest r) {
        Auth.admin(r);
        return file(service.transactionsCsv(null), "all-transactions.csv");
    }

    private static ResponseEntity<String> file(String body, String name) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + name).body(body);
    }
}
