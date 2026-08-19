package com.ruledbooks.erp.common.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;

public final class NetworkUtils {

    private NetworkUtils() {
        // Prevent instantiation of utility class
    }

    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return "UNKNOWN";
        }

        String[] headerNames = {
                "X-Forwarded-For",
                "Proxy-Client-IP",
                "WL-Proxy-Client-IP",
                "HTTP_CLIENT_IP",
                "HTTP_X_FORWARDED_FOR"
        };

        for (String header : headerNames) {
            String ip = request.getHeader(header);
            if (StringUtils.hasText(ip) && !"unknown".equalsIgnoreCase(ip)) {
                // If forwarded through multiple proxies, take the first IP
                return ip.split(",")[0].trim();
            }
        }

        return request.getRemoteAddr();
    }
}