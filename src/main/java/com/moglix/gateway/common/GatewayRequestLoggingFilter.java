package com.moglix.gateway.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class GatewayRequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(GatewayRequestLoggingFilter.class);

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        long startNanos = System.nanoTime();
        String uri = request.getRequestURI();
        String method = request.getMethod();
        String target = resolveTarget(uri);

        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            int status = response.getStatus();
            if ("/actuator/health".equals(uri) && status < 400) {
                log.debug("HTTP {} {} target={} status={} durationMs={}", method, uri, target, status, durationMs);
            } else if (status >= 500) {
                log.error("HTTP {} {} target={} status={} durationMs={}", method, uri, target, status, durationMs);
            } else if (status >= 400) {
                log.warn("HTTP {} {} target={} status={} durationMs={}", method, uri, target, status, durationMs);
            } else {
                log.info("HTTP {} {} target={} status={} durationMs={}", method, uri, target, status, durationMs);
            }
        }
    }

    private String resolveTarget(String uri) {
        if (uri != null && uri.startsWith("/intracity")) {
            return "INTRACITY_PROXY";
        }
        if (uri != null && uri.startsWith("/intercity")) {
            return "INTERCITY_PROXY";
        }
        return "GATEWAY";
    }
}
