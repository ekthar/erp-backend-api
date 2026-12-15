package com.none.erp.pricing.application.service;

import com.none.erp.coupon.domain.repository.CouponRepository;
import com.none.erp.pricing.application.dto.PricingDto;
import com.none.erp.pricing.domain.model.PricingModels.PriceItem;
import com.none.erp.pricing.domain.model.PricingModels.PriceList;
import com.none.erp.pricing.domain.repository.PricingRepository;
import com.none.erp.pricing.domain.repository.PromotionRepository;
import com.none.erp.product.contract.ProductContract;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PricingServiceTest {
    @Mock PricingRepository repository;
    @Mock PromotionRepository promotionRepository;
    @Mock CouponRepository couponRepository;
    @Mock ProductContract productContract;
    @Mock AuditLogWriter auditLogWriter;
    @Mock com.none.erp.outbox.application.OutboxEventAppender outboxEventAppender;
    private PricingService service;
    @BeforeEach void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = pricingService(promotionRepository, couponRepository);
    }
    @AfterEach void tearDown() { CurrentUserContext.clear(); }

    /** Assembles the facade from its collaborators, mirroring the Spring wiring. */
    private PricingService pricingService(PromotionRepository promotions, CouponRepository coupons) {
        return new PricingService(
                new PriceListCrudService(repository, productContract, auditLogWriter, outboxEventAppender),
                new PricingOrchestrationService(repository,
                        new PriceResolutionService(repository),
                        new PromotionEvaluator(repository, promotions, coupons)));
    }

    @Test void rejectsCouponWhenProviderIsNotConfigured() {
        // Coupon support is optional: a service assembled without it must reject coupon pricing.
        PricingService unconfigured = pricingService(null, null);
        when(repository.storeBelongsToOrganization(42L, 5L)).thenReturn(true);
        assertThatThrownBy(() -> unconfigured.calculate(new PricingDto.CalculateRequest(5L, 20L, null,
                        List.of(new PricingDto.CalculateLine(100L, null, 2L, new BigDecimal("1"))), null, "SAVE10")))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("Coupon pricing is not configured");
        verify(repository, never()).findApplicableItem(anyLong(), anyLong(), anyLong(), any(), anyLong(), any(), any(), any(), any());
    }

    @Test void rejectsFutureCalculationTimestamp() {
        when(repository.storeBelongsToOrganization(42L, 5L)).thenReturn(true);
        OffsetDateTime future = OffsetDateTime.now().plusHours(1);
        assertThatThrownBy(() -> service.calculate(new PricingDto.CalculateRequest(5L, null, null,
                        List.of(new PricingDto.CalculateLine(100L, null, 2L, BigDecimal.ONE)), future, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be in the future");
        verify(repository, never()).findApplicableItem(anyLong(), anyLong(), anyLong(), any(), anyLong(), any(), any(), any(), any());
    }

    @Test void calculatesTierPriceAndCustomerGroupDiscount() {
        when(repository.storeBelongsToOrganization(42L, 5L)).thenReturn(true);
        when(repository.findCustomerGroupPriceList(42L, 9L)).thenReturn(Optional.of(11L));
        when(repository.findCustomerGroupDiscount(42L, 9L)).thenReturn(Optional.of(new BigDecimal("10.00")));
        when(repository.findApplicableItem(eq(42L), eq(5L), eq(100L), isNull(), eq(2L), isNull(), any(), any(), eq(11L))).thenReturn(Optional.of(new PriceItem(1L, 11L, 100L, null, 2L, null, new BigDecimal("100.00"), new BigDecimal("5.000000"), null, 0L, OffsetDateTime.now(), OffsetDateTime.now())));
        var response = service.calculate(new PricingDto.CalculateRequest(5L, 20L, 9L, List.of(new PricingDto.CalculateLine(100L, null, 2L, new BigDecimal("5"))), null, null));
        assertThat(response.subtotal()).isEqualByComparingTo("500.00");
        assertThat(response.discountAmount()).isEqualByComparingTo("50.00");
        assertThat(response.total()).isEqualByComparingTo("450.00");
    }

    @Test void addItemRejectsProductOutsideOrganization() {
        when(repository.findPriceList(42L, 3L)).thenReturn(Optional.of(priceList()));
        when(productContract.existsInOrganization(42L, 100L)).thenReturn(false);

        assertThatThrownBy(() -> service.addItem(3L, addRequest()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found in your organization");
        verify(repository, never()).createItem(anyLong(), any());
    }

    @Test void addItemRejectsUnitNotBelongingToProduct() {
        when(repository.findPriceList(42L, 3L)).thenReturn(Optional.of(priceList()));
        when(productContract.existsInOrganization(42L, 100L)).thenReturn(true);
        when(productContract.productUnitBelongsToProduct(42L, 100L, 2L)).thenReturn(false);

        assertThatThrownBy(() -> service.addItem(3L, addRequest()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not belong to product");
        verify(repository, never()).createItem(anyLong(), any());
    }

    private static PriceList priceList() {
        OffsetDateTime now = OffsetDateTime.now();
        return new PriceList(3L, 42L, null, "PL-1", "Primary", "INR", false, now, null, true,
                0L, now, now, List.of());
    }

    private static PricingDto.AddPriceItemRequest addRequest() {
        return new PricingDto.AddPriceItemRequest(100L, null, 2L, null,
                new BigDecimal("10.00"), BigDecimal.ONE, null);
    }
}
