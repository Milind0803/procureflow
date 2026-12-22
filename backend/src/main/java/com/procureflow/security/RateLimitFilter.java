package com.procureflow.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.springframework.web.filter.OncePerRequestFilter;

/** Per-IP limit on unauthenticated auth endpoints. */
class RateLimitFilter extends OncePerRequestFilter {
    private static final int PER_MINUTE = 20;
    private final AttemptStore store;

    RateLimitFilter(AttemptStore store) {
        this.store = store;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        String uri = req.getRequestURI();
        return !(req.getMethod().equals("POST") && uri.startsWith("/api/v1/auth/")
                && !uri.endsWith("/refresh") && !uri.endsWith("/logout"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (store.increment("rl:auth:" + req.getRemoteAddr(), Duration.ofMinutes(1)) > PER_MINUTE) {
            res.setStatus(429);
            res.setContentType("application/json");
            res.getWriter().write("{\"success\":false,\"code\":\"RATE_LIMITED\",\"message\":\"Too many requests. Try again in a minute.\"}");
            return;
        }
        chain.doFilter(req, res);
    }
}
