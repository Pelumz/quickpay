package com.quickpay.audit;

import com.quickpay.common.Maps;
import com.quickpay.common.ServiceClient;
import com.quickpay.common.events.EventHandler;
import com.quickpay.common.events.QpEvent;
import com.quickpay.common.events.Topics;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/** Activity log for every service plus admin dashboard and CSV reports (3.0 AUDIT-AND-REPORTING in WayaQuick). */
@Service
public class ReportingService implements EventHandler {
    private final ActivityLogRepository logs;
    private final ServiceClient client;

    public ReportingService(ActivityLogRepository logs, ServiceClient client) {
        this.logs = logs;
        this.client = client;
    }

    @Override
    public Set<String> topics() {
        return Set.of(Topics.AUDIT);
    }

    @Override
    @Transactional
    public void handle(QpEvent e) {
        ActivityLog l = new ActivityLog();
        l.setMerchantId(Maps.str(e.data(), "merchantId"));
        l.setActorEmail(Maps.str(e.data(), "actorEmail"));
        l.setActorRole(Maps.str(e.data(), "actorRole"));
        l.setAction(Maps.str(e.data(), "action"));
        l.setDetails(Maps.str(e.data(), "details"));
        l.setSourceService(e.source());
        l.setEventId(e.id());
        l.setCreatedAt(Instant.now());
        logs.save(l);
    }

    public List<Map<String, Object>> merchantLogs(String merchantId) {
        return logs.findTop300ByMerchantIdOrderByIdDesc(merchantId).stream().map(ReportingService::view).toList();
    }

    public List<Map<String, Object>> allLogs(String merchantId) {
        return (merchantId == null || merchantId.isBlank() ? logs.findTop500ByOrderByIdDesc() : logs.findTop300ByMerchantIdOrderByIdDesc(merchantId))
                .stream().map(ReportingService::view).toList();
    }

    public Map<String, Object> dashboard() {
        Map<String, Object> d = new LinkedHashMap<>();
        List<Map<String, Object>> merchants = client.getList("identity", "/internal/merchants");
        d.put("merchants", merchants.size());
        d.put("kycPending", merchants.stream().filter(m -> "PENDING".equals(m.get("kycStatus"))).count());
        d.put("liveMerchants", merchants.stream().filter(m -> Boolean.TRUE.equals(m.get("liveEnabled"))).count());
        d.put("transactions", client.get("payment", "/internal/stats"));
        d.put("revenue", client.get("settlement", "/internal/revenue"));
        d.put("recentActivity", logs.findTop500ByOrderByIdDesc().stream().limit(12).map(ReportingService::view).toList());
        return d;
    }

    public String transactionsCsv(String merchantId) {
        List<Map<String, Object>> rows = merchantId == null
                ? client.getList("payment", "/internal/transactions?merchantId=")
                : client.getList("payment", "/internal/transactions?merchantId=" + merchantId);
        StringBuilder sb = new StringBuilder("reference,date,merchant,customer,channel,status,amount_ngn,fee_ngn,net_ngn,settlement_status,settlement_date\n");
        for (Map<String, Object> r : rows) {
            sb.append(csv(r.get("reference"))).append(',').append(csv(r.get("createdAt"))).append(',').append(csv(r.get("businessName"))).append(',')
                    .append(csv(r.get("customerEmail"))).append(',').append(csv(r.get("channel"))).append(',').append(csv(r.get("status"))).append(',')
                    .append(n(r.get("amount"))).append(',').append(n(r.get("fee"))).append(',').append(n(r.get("netAmount"))).append(',')
                    .append(csv(r.get("settlementStatus"))).append(',').append(csv(r.get("settlementDate"))).append('\n');
        }
        return sb.toString();
    }

    private static String n(Object kobo) {
        return kobo == null ? "" : String.format("%.2f", ((Number) kobo).longValue() / 100.0);
    }

    private static String csv(Object o) {
        if (o == null) return "";
        String s = o.toString();
        return s.contains(",") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    static Map<String, Object> view(ActivityLog l) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", l.getId());
        v.put("merchantId", l.getMerchantId());
        v.put("actorEmail", l.getActorEmail());
        v.put("actorRole", l.getActorRole());
        v.put("action", l.getAction());
        v.put("details", l.getDetails());
        v.put("sourceService", l.getSourceService());
        v.put("createdAt", l.getCreatedAt().toString());
        return v;
    }
}
