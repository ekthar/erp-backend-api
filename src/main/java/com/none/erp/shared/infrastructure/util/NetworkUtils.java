package com.none.erp.shared.infrastructure.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Resolves the client IP for rate limiting and audit trails. Forwarded headers are only honored
 * when the direct remote address matches the configured trusted-proxy list
 * ({@code app.security.trusted-proxies}; default empty = never trust), because headers are
 * client-controllable and would otherwise let any caller spoof its IP past brute-force controls.
 * Without a trusted proxy the direct remote address is returned as-is.
 */
@Component
public class NetworkUtils {

    private static final String UNKNOWN = "UNKNOWN";

    private final Set<String> trustedProxies;

    public NetworkUtils(@Value("${app.security.trusted-proxies:}") String trustedProxies) {
        this.trustedProxies = trustedProxies == null || trustedProxies.isBlank()
                ? Set.of()
                : Arrays.stream(trustedProxies.split(","))
                        .map(String::trim)
                        .filter(proxy -> !proxy.isEmpty())
                        .collect(Collectors.toUnmodifiableSet());
    }

    public String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return UNKNOWN;
        }

        String remoteAddr = request.getRemoteAddr();
        if (!trustedProxies.isEmpty() && remoteAddr != null && trustedProxies.contains(remoteAddr)) {
            String[] headerNames = {
                    "X-Forwarded-For",
                    "X-Real-IP",
                    "Proxy-Client-IP",
                    "WL-Proxy-Client-IP",
                    "HTTP_CLIENT_IP",
                    "HTTP_X_FORWARDED_FOR"
            };

            for (String header : headerNames) {
                String ip = request.getHeader(header);
                if (StringUtils.hasText(ip) && !"unknown".equalsIgnoreCase(ip)) {
                    return ip.split(",")[0].trim();
                }
            }
        }

        return remoteAddr;
    }
}
