package com.ruledbooks.erp.batch.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ruledbooks.erp.batch.application.dto.BatchDto;
import com.ruledbooks.erp.batch.domain.model.Batch;
import com.ruledbooks.erp.batch.domain.repository.BatchRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BatchServiceTest {

    @Mock
    private BatchRepository batchRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    @InjectMocks
    private BatchService batchService;

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void createBatchPreservesDatesAndDecimalValues() {
        CurrentUserContext.set(7L, 42L);
        when(batchRepository.productExists(100L, 42L)).thenReturn(true);
        when(batchRepository.existsByProductAndBatchNo(100L, 42L, "LOT-001"))
                .thenReturn(false);
        when(batchRepository.create(any(Batch.class), any(Long.class)))
                .thenAnswer(invocation -> {
                    Batch batch = invocation.getArgument(0);
                    return new Batch(
                            200L,
                            batch.getProductId(),
                            batch.getBatchNo(),
                            batch.getManufactureDate(),
                            batch.getExpiryDate(),
                            batch.getCostPrice(),
                            batch.getMrp(),
                            batch.getCreatedAt()
                    );
                });

        BatchDto.BatchResponse response = batchService.create(
                new BatchDto.CreateBatchRequest(
                        100L,
                        " LOT-001 ",
                        LocalDate.of(2026, 1, 1),
                        LocalDate.of(2027, 1, 1),
                        new BigDecimal("12.3400"),
                        new BigDecimal("18.9900")
                )
        );

        assertThat(response.id()).isEqualTo(200L);
        assertThat(response.batchNo()).isEqualTo("LOT-001");
        assertThat(response.costPrice()).isEqualByComparingTo("12.3400");
        assertThat(response.mrp()).isEqualByComparingTo("18.9900");
    }

    @Test
    void createBatchRejectsProductOutsideOrganization() {
        CurrentUserContext.set(7L, 42L);
        when(batchRepository.productExists(100L, 42L)).thenReturn(false);

        assertThatThrownBy(() -> batchService.create(
                new BatchDto.CreateBatchRequest(
                        100L,
                        "LOT-001",
                        null,
                        null,
                        BigDecimal.TEN,
                        BigDecimal.TEN
                )
        )).isInstanceOf(RuntimeException.class);
    }
}
