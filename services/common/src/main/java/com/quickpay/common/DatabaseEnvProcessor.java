package com.quickpay.common;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

/**
 * On Render all services share one Postgres (DATABASE_URL) but each keeps its own schema (QP_DB_SCHEMA),
 * so no service reads another's tables - same isolation as WayaQuick's separate databases.
 */
public class DatabaseEnvProcessor implements EnvironmentPostProcessor {
    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication app) {
        String url = env.getProperty("DATABASE_URL");
        String schema = env.getProperty("QP_DB_SCHEMA");
        Map<String, Object> props = new HashMap<>();
        if (url != null && url.startsWith("postgres")) {
            URI u = URI.create(url.replaceFirst("^postgres(ql)?://", "http://"));
            String[] ui = u.getUserInfo().split(":", 2);
            int port = u.getPort() > 0 ? u.getPort() : 5432;
            String jdbc = "jdbc:postgresql://" + u.getHost() + ":" + port + u.getPath() + "?sslmode=require";
            if (schema != null && !schema.isBlank()) jdbc += "&currentSchema=" + schema;
            props.put("spring.datasource.url", jdbc);
            props.put("spring.datasource.username", ui[0]);
            props.put("spring.datasource.password", ui.length > 1 ? ui[1] : "");
            props.put("spring.datasource.driver-class-name", "org.postgresql.Driver");
        }
        if (schema != null && !schema.isBlank()) {
            props.put("spring.jpa.properties.hibernate.default_schema", schema);
            props.put("spring.jpa.properties.jakarta.persistence.create-database-schemas", "true");
        }
        if (!props.isEmpty()) env.getPropertySources().addFirst(new MapPropertySource("quickpayDb", props));
    }
}
