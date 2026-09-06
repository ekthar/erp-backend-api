package com.none.erp.shared.infrastructure.ratelimit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.BoundValueOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApiRateLimitFilterTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private BoundValueOperations<String, String> valueOperations;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private boolean runFilter(ApiRateLimitFilter filter, HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        AtomicBoolean reachedEndOfChain = new AtomicBoolean(false);
        FilterChain chain = (req, res) -> reachedEndOfChain.set(true);
        filter.doFilter(request, response, chain);
        return reachedEndOfChain.get();
    }

    @Test
    void allowsRequestsAtOrUnderTheLimit() throws Exception {
        when(redisTemplate.boundValueOps(anyString())).thenReturn(valueOperations);
        when(valueOperations.increment()).thenReturn(1L, 2L);
        ApiRateLimitFilter filter = new ApiRateLimitFilter(redisTemplate, true, 2);

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse first = new MockHttpServletResponse();
        MockHttpServletResponse second = new MockHttpServletResponse();

        assertTrue(runFilter(filter, request, first));
        assertTrue(runFilter(filter, request, second));
        assertEquals(HttpServletResponse.SC_OK, first.getStatus());
        assertEquals(HttpServletResponse.SC_OK, second.getStatus());
    }

    @Test
    void answers429WithJsonBodyOnceTheLimitIsExceeded() throws Exception {
        when(redisTemplate.boundValueOps(anyString())).thenReturn(valueOperations);
        when(valueOperations.increment()).thenReturn(3L);
        ApiRateLimitFilter filter = new ApiRateLimitFilter(redisTemplate, true, 2);

        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean reachedEndOfChain = runFilter(filter, new MockHttpServletRequest(), response);

        assertFalse(reachedEndOfChain);
        assertEquals(429, response.getStatus());
        // getContentType appends the charset set by setCharacterEncoding.
        assertTrue(response.getContentType().startsWith("application/json"));
        assertEquals("60", response.getHeader("Retry-After"));
        assertTrue(response.getContentAsString().contains("\"error\":\"Too Many Requests\""));
    }

    @Test
    void passesThroughWithoutTouchingRedisWhenDisabled() throws Exception {
        ApiRateLimitFilter filter = new ApiRateLimitFilter(redisTemplate, false, 120);

        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(runFilter(filter, new MockHttpServletRequest(), response));
        verifyNoInteractions(redisTemplate);
    }

    @Test
    void failsOpenWhenRedisIsUnavailable() throws Exception {
        when(redisTemplate.boundValueOps(anyString())).thenReturn(valueOperations);
        when(valueOperations.increment())
                .thenThrow(new RedisConnectionFailureException("Redis is down"));
        ApiRateLimitFilter filter = new ApiRateLimitFilter(redisTemplate, true, 2);

        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(runFilter(filter, new MockHttpServletRequest(), response));
        assertEquals(HttpServletResponse.SC_OK, response.getStatus());
    }

    @Test
    void attributesAuthenticatedRequestsToTheJwtSubjectNotTheIp() throws Exception {
        when(redisTemplate.boundValueOps(anyString())).thenReturn(valueOperations);
        when(valueOperations.increment()).thenReturn(1L);
        ApiRateLimitFilter filter = new ApiRateLimitFilter(redisTemplate, true, 120);

        // The 3-arg constructor marks the token authenticated, like a real JWT filter would.
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ops-user", null, java.util.List.of()));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");

        assertTrue(runFilter(filter, request, new MockHttpServletResponse()));
        org.mockito.Mockito.verify(redisTemplate)
                .boundValueOps(org.mockito.ArgumentMatchers.startsWith(
                        ApiRateLimitFilter.KEY_PREFIX + "subject:ops-user:"));
    }

    @Test
    void attributesAnonymousRequestsToTheForwardedClientIp() throws Exception {
        when(redisTemplate.boundValueOps(anyString())).thenReturn(valueOperations);
        when(valueOperations.increment()).thenReturn(1L);
        ApiRateLimitFilter filter = new ApiRateLimitFilter(redisTemplate, true, 120);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.7, 10.0.0.2");

        assertTrue(runFilter(filter, request, new MockHttpServletResponse()));
        org.mockito.Mockito.verify(redisTemplate)
                .boundValueOps(org.mockito.ArgumentMatchers.startsWith(
                        ApiRateLimitFilter.KEY_PREFIX + "ip:203.0.113.7:"));
    }
}
