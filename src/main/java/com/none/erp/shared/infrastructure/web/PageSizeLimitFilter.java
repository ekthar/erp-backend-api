package com.none.erp.shared.infrastructure.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central cap on hand-rolled list-pagination parameters. List endpoints bind
 * raw {@code page}/{@code size} request params and pass them to jOOQ
 * {@code limit}/{@code offset}; without a cap any client could request
 * effectively unbounded result sets from every list API. Rather than editing
 * dozens of controllers/services, this filter normalizes the two parameter
 * names once, for every request, before they reach the MVC argument resolvers:
 *
 * <ul>
 *   <li>{@code page}: clamped to [0, {@value #MAX_PAGE}]. The upper bound also
 *       guards the {@code page * size} int multiplication used to derive SQL
 *       offsets from overflowing into negative values</li>
 *   <li>{@code size}: clamped to [1, {@value #MAX_SIZE}]; absent params are
 *       left untouched so each endpoint keeps its own declared default</li>
 * </ul>
 *
 * <p>Values that are not parseable as integers are passed through unchanged so
 * the normal type-conversion 400 path still applies.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PageSizeLimitFilter extends OncePerRequestFilter {

    /** Hard upper bound applied to every {@code size} request parameter. */
    public static final int MAX_SIZE = 200;

    /**
     * Hard upper bound applied to every {@code page} request parameter. With
     * {@link #MAX_SIZE} of 200 this bounds the derived SQL offset at
     * 100_000 * 200 = 20_000_000, comfortably inside int range, so the
     * {@code page * size} arithmetic can never overflow.
     */
    public static final int MAX_PAGE = 100_000;

    static final String PAGE_PARAM = "page";
    static final String SIZE_PARAM = "size";

    static int clampPage(int raw) {
        return Math.min(Math.max(raw, 0), MAX_PAGE);
    }

    static int clampSize(int raw) {
        return Math.min(Math.max(raw, 1), MAX_SIZE);
    }

    static String clampParam(String name, String value) {
        if (value == null || (!PAGE_PARAM.equals(name) && !SIZE_PARAM.equals(name))) {
            return value;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            int clamped = PAGE_PARAM.equals(name) ? clampPage(parsed) : clampSize(parsed);
            return String.valueOf(clamped);
        } catch (NumberFormatException e) {
            return value;
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        filterChain.doFilter(new PageSizeLimitRequestWrapper(request), response);
    }

    static final class PageSizeLimitRequestWrapper extends HttpServletRequestWrapper {

        PageSizeLimitRequestWrapper(HttpServletRequest request) {
            super(request);
        }

        @Override
        public String getParameter(String name) {
            return clampParam(name, super.getParameter(name));
        }

        @Override
        public String[] getParameterValues(String name) {
            String[] values = super.getParameterValues(name);
            if (values == null) {
                return null;
            }
            String[] clamped = values.clone();
            for (int i = 0; i < clamped.length; i++) {
                clamped[i] = clampParam(name, clamped[i]);
            }
            return clamped;
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            Map<String, String[]> source = super.getParameterMap();
            Map<String, String[]> clamped = new LinkedHashMap<>(source.size());
            for (Map.Entry<String, String[]> entry : source.entrySet()) {
                String[] values = entry.getValue();
                String[] copy = new String[values.length];
                for (int i = 0; i < values.length; i++) {
                    copy[i] = clampParam(entry.getKey(), values[i]);
                }
                clamped.put(entry.getKey(), copy);
            }
            return Collections.unmodifiableMap(clamped);
        }
    }
}
