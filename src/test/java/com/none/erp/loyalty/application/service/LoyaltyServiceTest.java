package com.none.erp.loyalty.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.loyalty.application.dto.LoyaltyDto;
import com.none.erp.loyalty.domain.model.LoyaltyAccount;
import com.none.erp.loyalty.domain.repository.LoyaltyRepository;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoyaltyServiceTest {
    @Mock LoyaltyRepository repository;
    @Mock AuditLogWriter auditLogWriter;
    private LoyaltyService service;

    @BeforeEach void setUp() { CurrentUserContext.set(7L, 42L); service = new LoyaltyService(repository, auditLogWriter, new ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())); }
    @AfterEach void tearDown() { CurrentUserContext.clear(); }

    @Test
    void createsAccountForTenantCustomer() {
        when(repository.customerExists(42L, 10L)).thenReturn(true);
        when(repository.findAccount(42L, 10L)).thenReturn(Optional.empty());
        LoyaltyAccount saved = account(30L, 10L, 0L);
        when(repository.createAccount(any(LoyaltyAccount.class))).thenReturn(saved);

        assertThat(service.createAccount(10L, new LoyaltyDto.CreateAccountRequest(" member-1 ")).accountNo()).isEqualTo("MEMBER-1");
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("LOYALTY_ACCOUNT"), eq(30L), eq("CREATE"), isNull(), anyString());
    }

    @Test
    void appliesNegativeRedemptionOnlyWhenRepositoryAcceptsBalance() {
        LoyaltyAccount existing = account(30L, 10L, 4L);
        LoyaltyAccount updated = new LoyaltyAccount(30L, 10L, "MEMBER-1", new BigDecimal("8.0000"), new BigDecimal("25.00"), "ACTIVE", 5L, existing.createdAt(), OffsetDateTime.now());
        when(repository.customerExists(42L, 10L)).thenReturn(true);
        when(repository.findAccount(42L, 10L)).thenReturn(Optional.of(existing));
        when(repository.updateBalance(eq(42L), eq(30L), eq(new BigDecimal("-2.0000")), eq(new BigDecimal("-5.00")), eq(4L))).thenReturn(Optional.of(updated));

        assertThat(service.adjust(10L, new LoyaltyDto.AdjustPointsRequest(new BigDecimal("-2"), new BigDecimal("-5"), "REDEEM", "R-1", null, null)).pointsBalance()).isEqualByComparingTo("8.0000");
        verify(repository).lockAccount(42L, 30L);
        verify(repository).createTransaction(any());
    }

    @Test
    void rejectsTooManyDecimalPlaces() {
        LoyaltyAccount existing = account(30L, 10L, 4L);
        when(repository.customerExists(42L, 10L)).thenReturn(true);
        when(repository.findAccount(42L, 10L)).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> service.adjust(10L, new LoyaltyDto.AdjustPointsRequest(new BigDecimal("1.00001"), BigDecimal.ZERO, "EARN", null, null, null)))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("decimal");
        verify(repository, never()).updateBalance(anyLong(), anyLong(), any(), any(), anyLong());
    }

    private LoyaltyAccount account(Long id, Long customerId, Long version) { OffsetDateTime now = OffsetDateTime.now(); return new LoyaltyAccount(id, customerId, "MEMBER-1", new BigDecimal("10.0000"), new BigDecimal("30.00"), "ACTIVE", version, now, now); }
}
