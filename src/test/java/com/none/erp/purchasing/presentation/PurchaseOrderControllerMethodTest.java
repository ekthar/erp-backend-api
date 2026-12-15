package com.none.erp.purchasing.presentation;

import com.none.erp.purchasing.application.dto.PurchasingDto;
import com.none.erp.purchasing.application.service.PurchasingService;
import com.none.erp.purchasing.presentation.rest.PurchaseOrderController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression test for PR issue #68: GET /purchase-orders/{id}/approve must be rejected as
 * 405 Method Not Allowed — it must never reach business logic (or a 500) — while the
 * intended POST /purchase-orders/{id}/approve keeps working.
 */
class PurchaseOrderControllerMethodTest {

    private PurchasingService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(PurchasingService.class);
        mvc = MockMvcBuilders.standaloneSetup(new PurchaseOrderController(service)).build();
    }

    @Test
    void getOnApproveIsRejectedAsMethodNotAllowed() throws Exception {
        mvc.perform(get("/api/v1/purchasing/purchase-orders/1/approve"))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(service);
    }

    @Test
    void postOnApproveStillReachesTheService() throws Exception {
        Mockito.when(service.approve(1L)).thenReturn(new PurchasingDto.OrderResponse(
                1L, 5L, 7L, 9L, "PO-2026-000001", "APPROVED", 1L,
                List.of(new PurchasingDto.OrderLineResponse(11L, 3L, 4L,
                        new BigDecimal("2.000000"), BigDecimal.ZERO, new BigDecimal("10.00")))));

        mvc.perform(post("/api/v1/purchasing/purchase-orders/1/approve"))
                .andExpect(status().isOk());

        verify(service).approve(1L);
    }
}
