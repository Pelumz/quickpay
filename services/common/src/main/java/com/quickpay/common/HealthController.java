package com.quickpay.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
public class HealthController {
    private final String service;
    private final JdbcTemplate jdbc;
    private final Instant started = Instant.now();

    public HealthController(@Value("${qp.service-name}") String service, JdbcTemplate jdbc) {
        this.service = service;
        this.jdbc = jdbc;
    }

    @GetMapping({"/health", "/api/v1/health"})
    public Map<String, Object> health() {
        String db;
        try {
            jdbc.queryForObject("select 1", Integer.class);
            db = "UP";
        } catch (Exception e) {
            db = "DOWN";
        }
        return Map.of("service", service, "status", "UP", "db", db, "startedAt", started.toString());
    }
}
