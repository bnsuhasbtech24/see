package com.securestorage.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private final Map<String, Integer> requestCountsPerIp = new ConcurrentHashMap<>();
    private final Map<String, Long> lastRequestTimePerIp = new ConcurrentHashMap<>();
    
    private static final int MAX_REQUESTS_PER_MINUTE = 5;
    private static final long TIME_WINDOW_MS = 60000; // 1 minute

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (request.getRequestURI().startsWith("/api/v1/auth/login")) {
            String clientIp = request.getRemoteAddr();
            long currentTime = System.currentTimeMillis();

            lastRequestTimePerIp.putIfAbsent(clientIp, currentTime);
            requestCountsPerIp.putIfAbsent(clientIp, 0);

            long timePassed = currentTime - lastRequestTimePerIp.get(clientIp);
            
            if (timePassed > TIME_WINDOW_MS) {
                // Reset window
                lastRequestTimePerIp.put(clientIp, currentTime);
                requestCountsPerIp.put(clientIp, 0);
            }

            int requests = requestCountsPerIp.get(clientIp);
            if (requests >= MAX_REQUESTS_PER_MINUTE) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.getWriter().write("Too many login attempts. Please try again later.");
                return;
            }

            requestCountsPerIp.put(clientIp, requests + 1);
        }

        filterChain.doFilter(request, response);
    }
}
