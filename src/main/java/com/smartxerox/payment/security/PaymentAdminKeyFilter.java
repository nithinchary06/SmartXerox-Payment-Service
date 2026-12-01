package com.smartxerox.payment.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class PaymentAdminKeyFilter extends OncePerRequestFilter {
    private static final String HEADER = "X-Payment-Admin-Key";
    private final String configuredKey;
    public PaymentAdminKeyFilter(String configuredKey) { this.configuredKey = configuredKey == null ? "" : configuredKey; }
    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        boolean refund = "POST".equals(request.getMethod()) && request.getRequestURI().matches("/api/v1/payments/[^/]+/refund");
        boolean internalLookup = "GET".equals(request.getMethod()) && request.getRequestURI().matches("/api/v1/payments/internal/order/[^/]+");
        return !(refund || internalLookup);
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                              FilterChain chain) throws ServletException, IOException {
        if (configuredKey.isBlank()) {
            response.setStatus(503); response.setContentType("application/json");
            response.getWriter().write("{\"status\":503,\"message\":\"Payment admin key is not configured\"}"); return;
        }
        String supplied = request.getHeader(HEADER);
        boolean valid = supplied != null && MessageDigest.isEqual(configuredKey.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8));
        if (!valid) {
            response.setStatus(401); response.setContentType("application/json");
            response.getWriter().write("{\"status\":401,\"message\":\"Valid payment admin key required\"}"); return;
        }
        chain.doFilter(request, response);
    }
}
