package com.quickpay.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/**
 * Reads the Bearer token into the request. /internal/** is service-to-service only and needs the
 * shared internal token, the same way WayaQuick's services trust each other behind the gateway.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthFilter extends OncePerRequestFilter {
    public static final String ATTR = "qp.principal";
    public static final String INTERNAL_HEADER = "X-QP-Internal";
    private final Jwt jwt;
    private final String internalToken;

    public AuthFilter(Jwt jwt, @Value("${QP_INTERNAL_TOKEN:quickpay-local-internal-token}") String internalToken) {
        this.jwt = jwt;
        this.internalToken = internalToken;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = req.getRequestURI();
        if (path.startsWith("/internal/")) {
            String given = req.getHeader(INTERNAL_HEADER);
            if (given == null || !MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8),
                    internalToken.getBytes(StandardCharsets.UTF_8))) {
                res.setStatus(401);
                res.setContentType("application/json");
                res.getWriter().write("{\"error\":\"Internal endpoint: service token required\",\"status\":401}");
                return;
            }
        }
        String header = req.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            Principal p = jwt.verify(header.substring(7));
            if (p != null) req.setAttribute(ATTR, p);
        }
        chain.doFilter(req, res);
    }
}
