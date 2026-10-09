package com.clinicbook.security;

import com.clinicbook.config.AppProperties;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Limita requisições por IP nos endpoints sem login (/api/public e /api/auth), em categorias independentes:
 * agendar, cancelar, consultar e autenticar. Estado em memória: vale por instância da aplicação.
 */
@Component
@ConditionalOnProperty(name = "app.rate-limit.enabled", havingValue = "true", matchIfMissing = true)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long IDLE_NANOS = TimeUnit.HOURS.toNanos(2);
    private static final int MAX_TRACKED = 100_000;

    private enum Category { BOOKING, CANCEL, READ, AUTH }

    private static final class Tracked {
        final Bucket bucket;
        volatile long lastSeenNanos = System.nanoTime();

        Tracked(Bucket bucket) {
            this.bucket = bucket;
        }
    }

    private final AppProperties.RateLimit limits;
    private final ConcurrentHashMap<String, Tracked> buckets = new ConcurrentHashMap<>();

    public RateLimitFilter(AppProperties props) {
        this.limits = props.rateLimit();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Category category = categorize(request);
        if (category == null) {
            chain.doFilter(request, response);
            return;
        }
        if (buckets.size() > MAX_TRACKED) {
            evictIdle();
        }
        Tracked t = buckets.computeIfAbsent(category + "|" + clientIp(request), k -> new Tracked(newBucket(category)));
        t.lastSeenNanos = System.nanoTime();
        ConsumptionProbe probe = t.bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            chain.doFilter(request, response);
            return;
        }
        long retryAfter = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1);
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(retryAfter));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"status\":429,\"title\":\"Too Many Requests\","
                + "\"detail\":\"Muitas requisições. Tente novamente em " + retryAfter + " segundos.\"}");
    }

    private static Category categorize(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if (path.startsWith("/api/auth/")) {
            return Category.AUTH;
        }
        if (!path.startsWith("/api/public/")) {
            return null;
        }
        if ("POST".equals(method) && path.endsWith("/appointments")) {
            return Category.BOOKING;
        }
        if ("DELETE".equals(method)) {
            return Category.CANCEL;
        }
        return Category.READ;
    }

    private Bucket newBucket(Category c) {
        Bandwidth limit = switch (c) {
            case BOOKING -> perHour(limits.bookingsPerHour());
            case CANCEL -> perHour(limits.cancelsPerHour());
            case READ -> perMinute(limits.readsPerMinute());
            case AUTH -> perMinute(limits.authPerMinute());
        };
        return Bucket.builder().addLimit(limit).build();
    }

    private static Bandwidth perHour(int n) {
        return Bandwidth.builder().capacity(n).refillIntervally(n, Duration.ofHours(1)).build();
    }

    private static Bandwidth perMinute(int n) {
        return Bandwidth.builder().capacity(n).refillIntervally(n, Duration.ofMinutes(1)).build();
    }

    private String clientIp(HttpServletRequest request) {
        if (limits.trustForwardedFor()) {
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                // com um proxy confiável, o último valor é o que ele mesmo acrescentou
                String[] parts = xff.split(",");
                return parts[parts.length - 1].trim();
            }
        }
        return request.getRemoteAddr();
    }

    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.MINUTES)
    void evictIdle() {
        long now = System.nanoTime();
        buckets.entrySet().removeIf(e -> now - e.getValue().lastSeenNanos > IDLE_NANOS);
    }
}
