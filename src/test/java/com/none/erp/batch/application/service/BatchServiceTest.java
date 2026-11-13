package com.none.erp.batch.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.batch.application.dto.BatchDto;
import com.none.erp.batch.domain.model.Batch;
import com.none.erp.batch.domain.exception.BatchExceptions;
import com.none.erp.batch.domain.repository.BatchRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
                            batch.getVersion(),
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
        assertThat(response.version()).isZero();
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
        )).isInstanceOf(BatchExceptions.ProductNotFound.class);
    }

    @Test
    void createBatchRejectsExpiryBeforeManufacture() {
        CurrentUserContext.set(7L, 42L);
        when(batchRepository.productExists(100L, 42L)).thenReturn(true);

        assertThatThrownBy(() -> batchService.create(
                new BatchDto.CreateBatchRequest(
                        100L,
                        "LOT-001",
                        LocalDate.of(2027, 1, 1),
                        LocalDate.of(2026, 1, 1),
                        BigDecimal.TEN,
                        BigDecimal.TEN
                )
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("before manufacture date");

        verify(batchRepository, never()).create(any(Batch.class), any(Long.class));
    }

    @Test
    void updateBatchWithMatchingVersionPersistsChangesAndAudits() {
        CurrentUserContext.set(7L, 42L);
        when(batchRepository.findById(200L, 42L))
                .thenReturn(Optional.of(batch(200L, 100L, 3L)));
        when(batchRepository.update(any(Batch.class), eq(42L), eq(3L)))
                .thenAnswer(invocation -> {
                    Batch changed = invocation.getArgument(0);
                    return Optional.of(new Batch(
                            changed.getId(),
                            changed.getProductId(),
                            changed.getBatchNo(),
                            changed.getManufactureDate(),
                            changed.getExpiryDate(),
                            changed.getCostPrice(),
                            changed.getMrp(),
                            changed.getVersion() + 1,
                            changed.getCreatedAt()
                    ));
                });

        BatchDto.BatchResponse response = batchService.update(
                200L,
                new BatchDto.UpdateBatchRequest(
                        LocalDate.of(2026, 5, 1),
                        LocalDate.of(2028, 5, 1),
                        new BigDecimal("14.0000"),
                        new BigDecimal("22.5000"),
                        3L
                )
        );

        assertThat(response.costPrice()).isEqualByComparingTo("14.0000");
        assertThat(response.mrp()).isEqualByComparingTo("22.5000");
        assertThat(response.version()).isEqualTo(4L);
        verify(batchRepository).update(any(Batch.class), eq(42L), eq(3L));
        verify(auditLogWriter).write(
                eq(42L),
                eq(7L),
                eq("PRODUCT_BATCH"),
                eq(200L),
                eq("UPDATE"),
                any(String.class),
                any(String.class)
        );
    }

    @Test
    void updateBatchThrowsVersionConflictWhenStale() {
        CurrentUserContext.set(7L, 42L);
        when(batchRepository.findById(200L, 42L))
                .thenReturn(Optional.of(batch(200L, 100L, 3L)));
        when(batchRepository.update(any(Batch.class), eq(42L), eq(2L)))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> batchService.update(
                200L,
                new BatchDto.UpdateBatchRequest(
                        null,
                        null,
                        BigDecimal.TEN,
                        BigDecimal.TEN,
                        2L
                )
        )).isInstanceOf(BatchExceptions.VersionConflict.class);
    }

    @Test
    void updateBatchRejectsExpiryBeforeManufacture() {
        CurrentUserContext.set(7L, 42L);
        when(batchRepository.findById(200L, 42L))
                .thenReturn(Optional.of(batch(200L, 100L, 3L)));

        assertThatThrownBy(() -> batchService.update(
                200L,
                new BatchDto.UpdateBatchRequest(
                        LocalDate.of(2028, 1, 1),
                        LocalDate.of(2027, 1, 1),
                        BigDecimal.TEN,
                        BigDecimal.TEN,
                        3L
                )
        )).isInstanceOf(IllegalArgumentException.class);

        verify(batchRepository, never()).update(any(Batch.class), any(Long.class), any(Long.class));
    }

    @Test
    void listBatchesFiltersByProductWhenProductIdProvided() {
        CurrentUserContext.set(7L, 42L);
        when(batchRepository.productExists(100L, 42L)).thenReturn(true);
        when(batchRepository.findByProductId(100L, 42L, 20, 0))
                .thenReturn(List.of(batch(200L, 100L, 0L)));
        when(batchRepository.countByProductId(100L, 42L)).thenReturn(1L);

        PageResponse<BatchDto.BatchResponse> response = batchService.list(100L, 0, 20);

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().getFirst().productId()).isEqualTo(100L);
        assertThat(response.totalElements()).isEqualTo(1L);
    }

    @Test
    void listBatchesReturnsOrganizationBatchesWhenProductIdOmitted() {
        CurrentUserContext.set(7L, 42L);
        when(batchRepository.findAllByOrganization(42L, 20, 0))
                .thenReturn(List.of(batch(200L, 100L, 0L), batch(201L, 101L, 0L)));
        when(batchRepository.countByOrganization(42L)).thenReturn(2L);

        PageResponse<BatchDto.BatchResponse> response = batchService.list(null, 0, 20);

        assertThat(response.content()).hasSize(2);
        assertThat(response.totalElements()).isEqualTo(2L);
        verify(batchRepository, never()).productExists(any(Long.class), any(Long.class));
    }

    @Test
    void listBatchesRejectsUnknownProductFilter() {
        CurrentUserContext.set(7L, 42L);
        when(batchRepository.productExists(999L, 42L)).thenReturn(false);

        assertThatThrownBy(() -> batchService.list(999L, 0, 20))
                .isInstanceOf(BatchExceptions.ProductNotFound.class);
    }

    private Batch batch(Long id, Long productId, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Batch(
                id,
                productId,
                "LOT-001",
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2027, 1, 1),
                new BigDecimal("12.0000"),
                new BigDecimal("18.0000"),
                version,
                now
        );
    }
}
