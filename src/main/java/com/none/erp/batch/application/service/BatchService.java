package com.none.erp.batch.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.batch.application.dto.BatchDto;
import com.none.erp.batch.domain.exception.BatchExceptions;
import com.none.erp.batch.domain.model.Batch;
import com.none.erp.batch.domain.repository.BatchRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class BatchService {


    private final BatchRepository batchRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public BatchService(
            BatchRepository batchRepository,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper
    ) {
        this.batchRepository = batchRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BatchDto.BatchResponse create(BatchDto.CreateBatchRequest request) {
        Long organizationId = requiredOrganizationId();

        if (!batchRepository.productExists(request.productId(), organizationId)) {
            throw new BatchExceptions.ProductNotFound(request.productId());
        }

        String batchNo = normalizeRequired(request.batchNo());
        if (batchRepository.existsByProductAndBatchNo(
                request.productId(),
                organizationId,
                batchNo
        )) {
            throw new BatchExceptions.AlreadyExists(batchNo);
        }

        validateDates(request.manufactureDate(), request.expiryDate());

        OffsetDateTime now = OffsetDateTime.now();
        Batch batch = new Batch(
                null,
                request.productId(),
                batchNo,
                request.manufactureDate(),
                request.expiryDate(),
                request.costPrice(),
                request.mrp(),
                request.supplierId(),
                0L,
                now
        );

        Batch saved = batchRepository.create(batch, organizationId);
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PRODUCT_BATCH",
                saved.getId(),
                ActionType.CREATE.name(),
                null,
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public BatchDto.BatchResponse get(Long id) {
        Long organizationId = effectiveOrganizationId();
        return batchRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new BatchExceptions.NotFound(id));
    }

    @Transactional
    public BatchDto.BatchResponse update(Long id, BatchDto.UpdateBatchRequest request) {
        Long organizationId = requiredOrganizationId();

        Batch existing = batchRepository.findById(id, organizationId)
                .orElseThrow(() -> new BatchExceptions.NotFound(id));

        validateDates(request.manufactureDate(), request.expiryDate());

        Batch changed = new Batch(
                existing.getId(),
                existing.getProductId(),
                existing.getBatchNo(),
                request.manufactureDate(),
                request.expiryDate(),
                request.costPrice(),
                request.mrp(),
                request.supplierId() != null ? request.supplierId() : existing.getSupplierId(),
                existing.getVersion(),
                existing.getCreatedAt()
        );

        Batch saved = batchRepository.update(changed, organizationId, request.expectedVersion())
                .orElseThrow(() -> new BatchExceptions.VersionConflict(id));

        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PRODUCT_BATCH",
                saved.getId(),
                ActionType.UPDATE.name(),
                toAuditJson(existing),
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<BatchDto.BatchResponse> list(
            Long productId,
            int page,
            int size
    ) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();

        if (productId != null && !batchRepository.productExists(productId, organizationId)) {
            throw new BatchExceptions.ProductNotFound(productId);
        }

        List<Batch> batches;
        long totalElements;
        if (productId == null) {
            batches = batchRepository.findAllByOrganization(organizationId, size, page * size);
            totalElements = batchRepository.countByOrganization(organizationId);
        } else {
            batches = batchRepository.findByProductId(productId, organizationId, size, page * size);
            totalElements = batchRepository.countByProductId(productId, organizationId);
        }

        List<BatchDto.BatchResponse> content = batches
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String normalizeRequired(String value) {
        return value.trim();
    }

    private BatchDto.BatchResponse mapToResponse(Batch batch) {
        return new BatchDto.BatchResponse(
                batch.getId(),
                batch.getProductId(),
                batch.getBatchNo(),
                batch.getManufactureDate(),
                batch.getExpiryDate(),
                batch.getCostPrice(),
                batch.getMrp(),
                batch.getSupplierId(),
                batch.getVersion(),
                batch.getCreatedAt()
        );
    }

    private void validateDates(LocalDate manufactureDate, LocalDate expiryDate) {
        if (manufactureDate != null
                && expiryDate != null
                && expiryDate.isBefore(manufactureDate)) {
            throw new IllegalArgumentException("Expiry date cannot be before manufacture date");
        }
    }

    private String toAuditJson(Batch batch) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", batch.getId());
        snapshot.put("productId", batch.getProductId());
        snapshot.put("batchNo", batch.getBatchNo());
        snapshot.put("manufactureDate", batch.getManufactureDate());
        snapshot.put("expiryDate", batch.getExpiryDate());
        snapshot.put("supplierId", batch.getSupplierId());
        snapshot.put("costPrice", batch.getCostPrice());
        snapshot.put("mrp", batch.getMrp());

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize batch audit snapshot", exception);
        }
    }

}
