package com.none.erp.shared.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PageSizeLimitFilterTest {

    private HttpServletRequest filtered(MockHttpServletRequest request) throws Exception {
        MockFilterChain chain = new MockFilterChain();
        new PageSizeLimitFilter().doFilter(request, new MockHttpServletResponse(), chain);
        return (HttpServletRequest) chain.getRequest();
    }

    @Test
    void clampsOversizedSizeToMaximum() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("size", "5000");
        assertEquals("200", filtered(request).getParameter("size"));
    }

    @Test
    void clampsZeroAndNegativeSizeToOne() throws Exception {
        MockHttpServletRequest zero = new MockHttpServletRequest();
        zero.setParameter("size", "0");
        assertEquals("1", filtered(zero).getParameter("size"));

        MockHttpServletRequest negative = new MockHttpServletRequest();
        negative.setParameter("size", "-5");
        assertEquals("1", filtered(negative).getParameter("size"));
    }

    @Test
    void clampsNegativePageToZero() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("page", "-3");
        assertEquals("0", filtered(request).getParameter("page"));
    }

    @Test
    void clampsOversizedPageSoOffsetMultiplicationCannotOverflow() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("page", "2000000000");
        assertEquals("100000", filtered(request).getParameter("page"));
    }

    @Test
    void leavesAbsentPaginationParamsUntouched() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("search", "abc");
        HttpServletRequest wrapped = filtered(request);
        assertNull(wrapped.getParameter("page"));
        assertNull(wrapped.getParameter("size"));
        assertEquals("abc", wrapped.getParameter("search"));
    }

    @Test
    void leavesNonPaginationParameterNamesUntouched() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        // e.g. OutboxAdminController uses `limit` and caps it itself with @Max(200)
        request.setParameter("limit", "5000");
        assertEquals("5000", filtered(request).getParameter("limit"));
    }

    @Test
    void passesUnparseableValuesThroughForNormalTypeConversion() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("size", "abc");
        assertEquals("abc", filtered(request).getParameter("size"));
    }

    @Test
    void parameterMapAndValuesStayConsistentWithGetParameter() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("size", "9999");
        request.setParameter("page", "2");
        HttpServletRequest wrapped = filtered(request);
        assertEquals(2, wrapped.getParameterMap().size());
        assertArrayEquals(new String[]{"200"}, wrapped.getParameterMap().get("size"));
        assertArrayEquals(new String[]{"2"}, wrapped.getParameterMap().get("page"));
        assertArrayEquals(new String[]{"200"}, wrapped.getParameterValues("size"));
    }
}
