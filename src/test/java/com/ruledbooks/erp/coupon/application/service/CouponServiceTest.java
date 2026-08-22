package com.ruledbooks.erp.coupon.application.service;

import com.ruledbooks.erp.coupon.application.dto.CouponDto;
import com.ruledbooks.erp.coupon.domain.model.Coupon;
import com.ruledbooks.erp.coupon.domain.repository.CouponRepository;
import com.ruledbooks.erp.sale.domain.repository.SaleRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponServiceTest {
    @Mock CouponRepository repository;
    @Mock SaleRepository saleRepository;
    @Mock AuditLogWriter auditLogWriter;
    private CouponService service;

    @BeforeEach void setUp() { CurrentUserContext.set(7L, 42L); service = new CouponService(repository, saleRepository, auditLogWriter); }
    @AfterEach void tearDown() { CurrentUserContext.clear(); }

    @Test
    void createsCouponWithNormalizedCode() {
        OffsetDateTime from = OffsetDateTime.now().minusDays(1); OffsetDateTime to = from.plusDays(10);
        when(repository.codeExists(42L, "SAVE10")).thenReturn(false);
        when(repository.create(any(Coupon.class))).thenReturn(coupon(10L, "SAVE10", from, to));
        assertThat(service.create(new CouponDto.CreateCouponRequest(" save10 ", null, from, to)).code()).isEqualTo("SAVE10");
    }

    @Test
    void validatesActiveCouponUsingServerTime() {
        OffsetDateTime from = OffsetDateTime.now().minusMinutes(1); OffsetDateTime to = OffsetDateTime.now().plusMinutes(10);
        when(repository.findByCode(42L, "SAVE10")).thenReturn(Optional.of(coupon(10L, "SAVE10", from, to)));
        CouponDto.ValidationResponse response = service.validate(new CouponDto.ValidateCouponRequest("save10"));
        assertThat(response.valid()).isTrue();
        assertThat(response.coupon().id()).isEqualTo(10L);
    }

    private Coupon coupon(Long id, String code, OffsetDateTime from, OffsetDateTime to) { OffsetDateTime now = OffsetDateTime.now(); return new Coupon(id, 42L, code, null, from, to, "ACTIVE", 0L, now, now); }
}
