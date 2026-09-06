package com.none.erp.shared.infrastructure.ratelimit;

import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * Fixed-window API rate limiter backed by Redis. Every request is attributed to
 * a client key — the JWT subject when the security chain has already
 * authenticated the caller, otherwise the client IP (first {@code
 * X-Forwarded-For} hop when behind a proxy) — and counted with a single Redis
 * {@code INCR} on {@code ratelimit:api:<key>:<epoch-minute>}. The counter key
 * embeds the epoch minute, so each window starts at zero and only the first
 * request in a window needs an {@code EXPIRE}; the window capacity is the
 * configured {@code requests-per-minute} (see the {@code app.rate-limit.*}
 * keys in application.properties).
 *
 * <p>In addition to the per-client limit, authenticated requests with an effective
 * organization ({@link CurrentUserContext#getEffectiveOrganizationId()}) are counted a
 * second time on {@code ratelimit:org:<orgId>:<epoch-minute>} with the coarser
 * {@code app.rate-limit.org-requests-per-minute} capacity (default 1200) — noisy-neighbor
 * protection that bounds the blast radius of one tenant. Super admins (no effective org)
 * and anonymous traffic are not org-counted.</p>
 *
 * <p>Failure policy is fail-open on purpose: a Redis outage must not take the
 * API down, so any Redis exception is logged and the request is allowed
 * through. The same applies while the filter is disabled via
 * {@code app.rate-limit.enabled=false} (e.g. locally).</p>
 *
 * <p>Registered as a plain {@link Component} like {@code PageSizeLimitFilter};
 * with no {@code @Order} it lands at lowest precedence, i.e. downstream of the
 * security filter chain (registered at order -100), which is what makes the
 * JWT subject available via {@link SecurityContextHolder}.</p>
 */
@Component
public class ApiRateLimitFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiRateLimitFilter.class);

    static final String KEY_PREFIX = "ratelimit:api:";
    static final String ORG_KEY_PREFIX = "ratelimit:org:";
    static final String ANONYMOUS_PRINCIPAL = "anonymousUser";
    private static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";
    private static final long WINDOW_SECONDS = 60;
    private static final String ANONYMOUS_KEY_PREFIX = "ip:";

    private final StringRedisTemplate redisTemplate;
    private final boolean enabled;
    private final int requestsPerMinute;
    private final int orgRequestsPerMinute;

    public ApiRateLimitFilter(
            StringRedisTemplate redisTemplate,
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.requests-per-minute:120}") int requestsPerMinute,
            @Value("${app.rate-limit.org-requests-per-minute:1200}") int orgRequestsPerMinute) {
        this.redisTemplate = redisTemplate;
        this.enabled = enabled;
        this.requestsPerMinute = requestsPerMinute;
        this.orgRequestsPerMinute = orgRequestsPerMinute;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (!enabled || requestsPerMinute <= 0) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = clientKey(request);
        long windowIndex = System.currentTimeMillis() / (WINDOW_SECONDS * 1000);
        String key = KEY_PREFIX + clientKey + ":" + windowIndex;

        try {
            Long count = redisTemplate.boundValueOps(key).increment();
            if (count != null && count == 1L) {
                // Only the first request of a window needs the TTL; later INCRs
                // share the key and its expiry.
                redisTemplate.expire(key, Duration.ofSeconds(WINDOW_SECONDS));
            }
            if (count != null && count > requestsPerMinute) {
                LOGGER.warn("Rate limit exceeded for client {} ({} requests in current {}s window)",
                        clientKey, count, WINDOW_SECONDS);
                respondTooManyRequests(response);
                return;
            }

            // Noisy-neighbor protection: a second, coarser limit per ORGANIZATION so one
            // tenant with many users or scripts cannot starve the others. Uses the effective
            // organization id (null for super admins, who operate cross-tenant, and for
            // unauthenticated requests — the per-user/IP limit still applies to those).
            Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
            if (organizationId != null && orgRequestsPerMinute > 0) {
                String orgKey = ORG_KEY_PREFIX + organizationId + ":" + windowIndex;
                Long orgCount = redisTemplate.boundValueOps(orgKey).increment();
                if (orgCount != null && orgCount == 1L) {
                    redisTemplate.expire(orgKey, Duration.ofSeconds(WINDOW_SECONDS));
                }
                if (orgCount != null && orgCount > orgRequestsPerMinute) {
                    LOGGER.warn("Organization rate limit exceeded for org {} ({} requests in current {}s window)",
                            organizationId, orgCount, WINDOW_SECONDS);
                    respondTooManyRequests(response);
                    return;
                }
            }
        } catch (Exception exception) {
            // Fail open: availability beats strict limiting when Redis is down.
            LOGGER.warn("Rate limiter could not reach Redis; allowing request for client {}", clientKey, exception);
        }

        filterChain.doFilter(request, response);
    }

    /**
     * JWT subject when an authenticated request reached the filter (it runs
     * after the security chain), otherwise the client IP. Proxied deployments
     * are covered by taking the first {@code X-Forwarded-For} hop, the address
     * the edge proxy saw.
     */
    private String clientKey(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getName() != null
                && !ANONYMOUS_PRINCIPAL.equals(authentication.getName())) {
            return "subject:" + authentication.getName();
        }

        String forwardedFor = request.getHeader(FORWARDED_FOR_HEADER);
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return ANONYMOUS_KEY_PREFIX + forwardedFor.split(",")[0].trim();
        }
        return ANONYMOUS_KEY_PREFIX + request.getRemoteAddr();
    }

    private void respondTooManyRequests(HttpServletResponse response) throws IOException {
        // SC_TOO_MANY_REQUESTS is absent from this servlet API version.
        response.setStatus(429);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Retry-After", String.valueOf(WINDOW_SECONDS));
        response.getWriter().write(
                "{\"status\":429,\"error\":\"Too Many Requests\","
                        + "\"message\":\"API rate limit exceeded. Try again shortly.\"}");
    }
}
