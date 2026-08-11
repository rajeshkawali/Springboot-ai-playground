package com.rajeshkawali.guardrails;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A real, enforced fixed-window rate limiter - registered (see {@link GuardrailsConfig}) on
 * {@code /api/v1/*} specifically, not the whole app, so it doesn't throttle actuator/Swagger.
 * In-memory and per-instance, which is the right scope for a single-instance educational app;
 * a multi-instance deployment would need a shared store (Redis - see Module 19) instead of a
 * local map, since each instance would otherwise count independently.
 */
final class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_REQUESTS_PER_WINDOW = 30;
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String clientId = request.getRemoteAddr();
        Window window = windows.computeIfAbsent(clientId, id -> new Window());

        if (!window.tryConsume()) {
            response.setStatus(429);
            response.setContentType("application/json;charset=UTF-8");
            // Built by hand rather than via Jackson: this is a fixed, tiny JSON shape, and
            // it sidesteps a real bug this filter had - a private `new ObjectMapper()` with
            // no JavaTimeModule registered failed to serialize ApiError's Instant field,
            // which surfaced downstream as a confusing HttpMessageNotWritableException on
            // an unrelated later request rather than a clear error on this one.
            response.getWriter().write("""
                    {"timestamp":"%s","status":429,"error":"Too Many Requests",\
                    "message":"Rate limit exceeded: max %d requests per minute.","path":"%s"}\
                    """.formatted(Instant.now(), MAX_REQUESTS_PER_WINDOW, escapeJson(request.getRequestURI())));
            return;
        }
        chain.doFilter(request, response);
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static final class Window {
        private final AtomicInteger count = new AtomicInteger(0);
        private volatile Instant windowStart = Instant.now();

        synchronized boolean tryConsume() {
            Instant now = Instant.now();
            if (Duration.between(windowStart, now).compareTo(WINDOW) >= 0) {
                windowStart = now;
                count.set(0);
            }
            return count.incrementAndGet() <= MAX_REQUESTS_PER_WINDOW;
        }
    }
}
