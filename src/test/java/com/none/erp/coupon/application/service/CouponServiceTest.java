package com.none.erp.coupon.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.coupon.application.dto.CouponDto;
import com.none.erp.coupon.domain.model.Coupon;
import com.none.erp.coupon.domain.model.CouponRedemption;
import com.none.erp.coupon.domain.repository.CouponRepository;
import com.none.erp.pricing.domain.repository.PromotionRepository;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CouponServiceTest {

    @Mock
    private CouponRepository repository;

    @Mock
    private SaleRepository saleRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    @Mock
    private PromotionRepository promotionRepository;

    private CouponService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new CouponService(repository, saleRepository, auditLogWriter, promotionRepository,
                new ObjectMapper()
                        .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                        .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void createsCouponWithNormalizedCode() {
        OffsetDateTime from = OffsetDateTime.now().minusDays(1);
        OffsetDateTime to = from.plusDays(10);
        when(repository.codeExists(42L, "SAVE10")).thenReturn(false);
        when(repository.create(any(Coupon.class))).thenReturn(coupon(10L, "SAVE10", null, from, to));

        CouponDto.CouponResponse response = service.create(
                new CouponDto.CreateCouponRequest(" save10 ", null, from, to));

        assertThat(response.code()).isEqualTo("SAVE10");
    }

    @Test
    void validatesActiveCouponUsingServerTime() {
        OffsetDateTime from = OffsetDateTime.now().minusMinutes(1);
        OffsetDateTime to = OffsetDateTime.now().plusMinutes(10);
        when(repository.findByCode(42L, "SAVE10"))
                .thenReturn(Optional.of(coupon(10L, "SAVE10", null, from, to)));

        CouponDto.ValidationResponse response = service.validate(
                new CouponDto.ValidateCouponRequest("save10"));

        assertThat(response.valid()).isTrue();
        assertThat(response.coupon().id()).isEqualTo(10L);
    }

    @Test
    void redeemsCouponOnceAndReservesLinkedPromotionUsage() {
        OffsetDateTime from = OffsetDateTime.now().minusMinutes(1);
        OffsetDateTime to = OffsetDateTime.now().plusMinutes(10);
        Coupon coupon = coupon(10L, "SAVE10", 88L, from, to);
        when(repository.findByCode(42L, "SAVE10")).thenReturn(Optional.of(coupon));
        when(repository.findRedemption(42L, 10L, 55L)).thenReturn(Optional.empty());
        when(repository.findSaleCouponDiscount(42L, 55L, 10L)).thenReturn(Optional.of(new BigDecimal("10.00")));
        when(saleRepository.findById(55L, 42L)).thenReturn(Optional.of(completedSale()));
        when(promotionRepository.reserveRedemption(42L, 88L)).thenReturn(true);
        when(repository.createRedemption(any(Long.class), any(CouponRedemption.class)))
                .thenAnswer(invocation -> invocation.getArgument(1));

        CouponDto.RedemptionResponse response = service.redeem(
                "save10",
                new CouponDto.RedeemCouponRequest(55L, new BigDecimal("10.00")));

        assertThat(response.saleId()).isEqualTo(55L);
        verify(promotionRepository).reserveRedemption(42L, 88L);
    }

    @Test
    void rejectsRedemptionWhenPromotionUsageLimitIsReached() {
        OffsetDateTime from = OffsetDateTime.now().minusMinutes(1);
        OffsetDateTime to = OffsetDateTime.now().plusMinutes(10);
        when(repository.findByCode(42L, "SAVE10"))
                .thenReturn(Optional.of(coupon(10L, "SAVE10", 88L, from, to)));
        when(repository.findRedemption(42L, 10L, 55L)).thenReturn(Optional.empty());
        when(repository.findSaleCouponDiscount(42L, 55L, 10L)).thenReturn(Optional.of(new BigDecimal("10.00")));
        when(saleRepository.findById(55L, 42L)).thenReturn(Optional.of(completedSale()));
        when(promotionRepository.reserveRedemption(42L, 88L)).thenReturn(false);

        assertThatThrownBy(() -> service.redeem(
                "save10",
                new CouponDto.RedeemCouponRequest(55L, new BigDecimal("10.00"))))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("usage limit");
        verify(repository, never()).createRedemption(any(), any());
    }

    @Test
    void rejectsRedemptionAboveTheDiscountRecordedOnTheSale() {
        OffsetDateTime from = OffsetDateTime.now().minusMinutes(1);
        OffsetDateTime to = OffsetDateTime.now().plusMinutes(10);
        when(repository.findByCode(42L, "SAVE10"))
                .thenReturn(Optional.of(coupon(10L, "SAVE10", null, from, to)));
        when(repository.findRedemption(42L, 10L, 55L)).thenReturn(Optional.empty());
        when(repository.findSaleCouponDiscount(42L, 55L, 10L)).thenReturn(Optional.of(new BigDecimal("5.00")));
        when(saleRepository.findById(55L, 42L)).thenReturn(Optional.of(completedSale()));

        assertThatThrownBy(() -> service.redeem(
                "save10",
                new CouponDto.RedeemCouponRequest(55L, new BigDecimal("10.00"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds the coupon discount recorded on sale");
        verify(repository, never()).createRedemption(any(), any());
    }

    @Test
    void rejectsRedemptionWhenNoCouponDiscountIsRecordedOnTheSale() {
        OffsetDateTime from = OffsetDateTime.now().minusMinutes(1);
        OffsetDateTime to = OffsetDateTime.now().plusMinutes(10);
        when(repository.findByCode(42L, "SAVE10"))
                .thenReturn(Optional.of(coupon(10L, "SAVE10", null, from, to)));
        when(repository.findRedemption(42L, 10L, 55L)).thenReturn(Optional.empty());
        when(repository.findSaleCouponDiscount(42L, 55L, 10L)).thenReturn(Optional.empty());
        when(saleRepository.findById(55L, 42L)).thenReturn(Optional.of(saleWithoutDiscount()));

        assertThatThrownBy(() -> service.redeem(
                "save10",
                new CouponDto.RedeemCouponRequest(55L, new BigDecimal("1.00"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds the coupon discount recorded on sale");
        verify(repository, never()).createRedemption(any(), any());
    }

    private Coupon coupon(
            Long id,
            String code,
            Long promotionId,
            OffsetDateTime from,
            OffsetDateTime to) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Coupon(id, 42L, code, promotionId, from, to, "ACTIVE", 0L, now, now);
    }

    private Sale completedSale() {
        return saleWithDiscount(BigDecimal.ZERO);
    }

    private Sale saleWithoutDiscount() {
        return saleWithDiscount(null);
    }

    private Sale saleWithDiscount(BigDecimal discountAmount) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Sale(
                55L,
                42L,
                1L,
                1L,
                1L,
                "S-55",
                "POS",
                "COMPLETED",
                null,
                7L,
                LocalDate.now(),
                now,
                new BigDecimal("10.00"),
                discountAmount,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("10.00"),
                "INR",
                null,
                "sale-55",
                0L,
                now,
                now,
                List.of());
    }
}
