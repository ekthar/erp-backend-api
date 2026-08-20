package com.ruledbooks.erp.batch.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.batch.application.dto.BatchDto;
import com.ruledbooks.erp.batch.domain.exception.BatchExceptions;
import com.ruledbooks.erp.batch.domain.model.Batch;
import com.ruledbooks.erp.batch.domain.repository.BatchRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BatchService {

    private static final int MAX_PAGE_SIZE = 100;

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

        OffsetDateTime now = OffsetDateTime.now();
        Batch batch = new Batch(
                null,
                request.productId(),
                batchNo,
                request.manufactureDate(),
                request.expiryDate(),
                request.costPrice(),
                request.mrp(),
                now
        );

        Batch saved = batchRepository.create(batch, organizationId);
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PRODUCT_BATCH",
                saved.getId(),
                "CREATE",
                null,
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public BatchDto.BatchResponse get(Long id) {
        Long organizationId = requiredOrganizationId();
        return batchRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new BatchExceptions.NotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<BatchDto.BatchResponse> list(
            Long productId,
            int page,
            int size
    ) {
        validatePage(page, size);
        Long organizationId = requiredOrganizationId();

        if (!batchRepository.productExists(productId, organizationId)) {
            throw new BatchExceptions.ProductNotFound(productId);
        }

        long totalElements = batchRepository.countByProductId(productId, organizationId);
        List<BatchDto.BatchResponse> content = batchRepository
                .findByProductId(productId, organizationId, size, page * size)
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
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
                batch.getCreatedAt()
        );
    }

    private String toAuditJson(Batch batch) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", batch.getId());
        snapshot.put("productId", batch.getProductId());
        snapshot.put("batchNo", batch.getBatchNo());
        snapshot.put("manufactureDate", batch.getManufactureDate());
        snapshot.put("expiryDate", batch.getExpiryDate());
        snapshot.put("costPrice", batch.getCostPrice());
        snapshot.put("mrp", batch.getMrp());

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize batch audit snapshot", exception);
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be greater than or equal to zero");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
