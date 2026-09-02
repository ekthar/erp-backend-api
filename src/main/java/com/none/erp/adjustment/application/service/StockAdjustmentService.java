package com.none.erp.adjustment.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.adjustment.application.dto.StockAdjustmentDto;
import com.none.erp.adjustment.domain.exception.StockAdjustmentExceptions;
import com.none.erp.adjustment.domain.model.AdjustmentStatus;
import com.none.erp.adjustment.domain.model.StockAdjustment;
import com.none.erp.adjustment.domain.model.StockAdjustmentLine;
import com.none.erp.adjustment.domain.repository.StockAdjustmentRepository;
import com.none.erp.adjustment.event.InventoryAdjustedEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.domain.model.InventoryBalance;
import com.none.erp.inventory.domain.model.InventoryScope;
import com.none.erp.inventory.domain.model.MovementType;
import com.none.erp.inventory.domain.repository.InventoryBalanceRepository;
import com.none.erp.inventory.domain.repository.InventoryMovementRepository;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class StockAdjustmentService {


    private final StockAdjustmentRepository adjustmentRepository;
    private final InventoryMovementRepository movementRepository;
    private final InventoryBalanceRepository balanceRepository;
    private final InventoryMovementService inventoryMovementService;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final OutboxEventAppender outboxEventAppender;

    public StockAdjustmentService(
            StockAdjustmentRepository adjustmentRepository,
            InventoryMovementRepository movementRepository,
            InventoryBalanceRepository balanceRepository,
            InventoryMovementService inventoryMovementService,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper,
            OutboxEventAppender outboxEventAppender
    ) {
        this.adjustmentRepository = adjustmentRepository;
        this.movementRepository = movementRepository;
        this.balanceRepository = balanceRepository;
        this.inventoryMovementService = inventoryMovementService;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.outboxEventAppender = outboxEventAppender;
    }

    @Transactional
    public StockAdjustmentDto.Response create(StockAdjustmentDto.CreateRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        Long storeId = adjustmentRepository.findStoreIdForWarehouse(request.warehouseId(), organizationId);
        if (storeId == null) {
            throw new StockAdjustmentExceptions.WarehouseNotFound(request.warehouseId());
        }

        OffsetDateTime now = OffsetDateTime.now();
        StockAdjustment draft = new StockAdjustment(
                null,
                storeId,
                request.warehouseId(),
                normalizeRequired(request.adjustmentNo()).toUpperCase(Locale.ROOT),
                normalizeRequired(request.reason()),
                AdjustmentStatus.DRAFT.code(),
                userId,
                null,
                0L,
                now,
                now,
                List.of()
        );
        StockAdjustment saved = adjustmentRepository.create(draft)
                .orElseThrow(() -> new IllegalStateException("Stock adjustment was not created"));

        List<StockAdjustmentLine> lines = prepareLines(
                saved.getId(),
                request.warehouseId(),
                request.lines(),
                organizationId
        );
        adjustmentRepository.replaceDraftLines(saved.getId(), organizationId, lines);
        StockAdjustment complete = adjustmentRepository.findById(saved.getId(), organizationId)
                .orElseThrow(() -> new StockAdjustmentExceptions.NotFound(saved.getId()));

        auditLogWriter.write(
                organizationId,
                userId,
                "STOCK_ADJUSTMENT",
                complete.getId(),
                ActionType.CREATE.name(),
                null,
                toAuditJson(complete)
        );
        return mapToResponse(complete);
    }

    @Transactional(readOnly = true)
    public StockAdjustmentDto.Response get(Long id) {
        Long organizationId = effectiveOrganizationId();
        return adjustmentRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new StockAdjustmentExceptions.NotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<StockAdjustmentDto.Response> list(int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        long totalElements = adjustmentRepository.count(organizationId);
        List<StockAdjustmentDto.Response> content = adjustmentRepository
                .findAll(organizationId, size, page * size)
                .stream()
                .map(this::mapToResponse)
                .toList();
        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public StockAdjustmentDto.Response update(
            Long id,
            StockAdjustmentDto.UpdateRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        StockAdjustment existing = adjustmentRepository.findById(id, organizationId)
                .orElseThrow(() -> new StockAdjustmentExceptions.NotFound(id));
        ensureDraft(existing);

        List<StockAdjustmentLine> lines = prepareLines(
                id,
                existing.getWarehouseId(),
                request.lines(),
                organizationId
        );
        StockAdjustment changed = new StockAdjustment(
                existing.getId(),
                existing.getStoreId(),
                existing.getWarehouseId(),
                existing.getAdjustmentNo(),
                normalizeRequired(request.reason()),
                existing.getStatus(),
                existing.getCreatedBy(),
                existing.getApprovedBy(),
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                lines
        );

        adjustmentRepository.updateDraft(changed, organizationId, request.expectedVersion())
                .orElseThrow(() -> new StockAdjustmentExceptions.VersionConflict(id));
        adjustmentRepository.replaceDraftLines(id, organizationId, lines);
        StockAdjustment saved = adjustmentRepository.findById(id, organizationId)
                .orElseThrow(() -> new StockAdjustmentExceptions.NotFound(id));

        auditLogWriter.write(
                organizationId,
                requiredUserId(),
                "STOCK_ADJUSTMENT",
                saved.getId(),
                ActionType.UPDATE.name(),
                toAuditJson(existing),
                toAuditJson(saved)
        );
        return mapToResponse(saved);
    }

    @Transactional
    public StockAdjustmentDto.Response approve(
            Long id,
            StockAdjustmentDto.ApprovalRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        StockAdjustment existing = adjustmentRepository.findById(id, organizationId)
                .orElseThrow(() -> new StockAdjustmentExceptions.NotFound(id));
        ensureDraft(existing);

        List<StockAdjustmentLine> lines = recomputeVariances(existing, organizationId);
        if (lines.stream().noneMatch(line -> line.getVarianceQuantity().signum() != 0)) {
            throw new StockAdjustmentExceptions.EmptyVariance(id);
        }

        // Replace the draft lines BEFORE flipping the status so the posted movements
        // reference the surviving (re-inserted) line ids in their idempotency keys.
        List<StockAdjustmentLine> savedLines = adjustmentRepository.replaceDraftLines(id, organizationId, lines);

        adjustmentRepository.approve(
                        id,
                        organizationId,
                        userId,
                        request.expectedVersion(),
                        OffsetDateTime.now()
                )
                .orElseThrow(() -> new StockAdjustmentExceptions.VersionConflict(id));

        for (StockAdjustmentLine line : savedLines) {
            if (line.getVarianceQuantity().signum() == 0) {
                continue;
            }
            inventoryMovementService.postForWorkflow(new InventoryDto.CreateMovementRequest(
                    existing.getWarehouseId(),
                    line.getProductId(),
                    line.getProductBatchId(),
                    line.getProductUnitId(),
                    MovementType.ADJUSTMENT.name(),
                    line.getVarianceQuantity(),
                    line.getUnitCost(),
                    "STOCK_ADJUSTMENT",
                    existing.getId(),
                    OffsetDateTime.now(),
                    "adjustment:" + existing.getId() + ":line:" + line.getId()
            ), organizationId);
        }

        StockAdjustment approved = adjustmentRepository.findById(id, organizationId)
                .orElseThrow(() -> new StockAdjustmentExceptions.NotFound(id));

        auditLogWriter.write(
                organizationId,
                userId,
                "STOCK_ADJUSTMENT",
                approved.getId(),
                ActionType.APPROVE.name(),
                toAuditJson(existing),
                toAuditJson(approved)
        );

        List<InventoryAdjustedEvent.Line> eventLines = approved.getLines().stream()
                .map(line -> new InventoryAdjustedEvent.Line(
                        line.getProductId(), line.getProductBatchId(), line.getProductUnitId(),
                        line.getSystemQuantity(), line.getCountedQuantity(), line.getVarianceQuantity(),
                        line.getUnitCost()))
                .toList();
        outboxEventAppender.append(new InventoryAdjustedEvent(
                organizationId, approved.getId(), approved.getStoreId(), approved.getWarehouseId(),
                approved.getAdjustmentNo(), approved.getReason(), eventLines, OffsetDateTime.now()));
        return mapToResponse(approved);
    }

    private List<StockAdjustmentLine> recomputeVariances(
            StockAdjustment adjustment,
            Long organizationId
    ) {
        return adjustment.getLines().stream()
                .sorted(Comparator.comparing(this::lineKey))
                .map(line -> {
                    InventoryScope scope = movementRepository.findScope(
                                    adjustment.getWarehouseId(),
                                    line.getProductId(),
                                    line.getProductBatchId(),
                                    line.getProductUnitId(),
                                    organizationId
                            )
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "Unable to resolve inventory line for adjustment " + adjustment.getId()
                            ));
                    balanceRepository.lockScope(scope);
                    BigDecimal liveSystemQuantity = balanceRepository.findByKey(scope)
                            .map(InventoryBalance::getQuantity)
                            .orElse(BigDecimal.ZERO);
                    BigDecimal variance = line.getCountedQuantity().subtract(liveSystemQuantity);

                    return new StockAdjustmentLine(
                            line.getId(),
                            adjustment.getId(),
                            line.getProductId(),
                            line.getProductBatchId(),
                            line.getProductUnitId(),
                            liveSystemQuantity,
                            line.getCountedQuantity(),
                            variance,
                            line.getUnitCost()
                    );
                })
                .toList();
    }

    private List<StockAdjustmentLine> prepareLines(
            Long adjustmentId,
            Long warehouseId,
            List<StockAdjustmentDto.LineRequest> requests,
            Long organizationId
    ) {
        Set<String> keys = new HashSet<>();
        return requests.stream()
                .map(request -> {
                    String key = request.productId() + ":"
                            + request.productBatchId() + ":"
                            + request.productUnitId();
                    if (!keys.add(key)) {
                        throw new IllegalArgumentException("Duplicate inventory line: " + key);
                    }
                    validateProductReferences(request, organizationId);

                    InventoryScope scope = movementRepository.findScope(
                                    warehouseId,
                                    request.productId(),
                                    request.productBatchId(),
                                    request.productUnitId(),
                                    organizationId
                            )
                            .orElseThrow(() -> new IllegalArgumentException("Unable to resolve inventory line"));
                    BigDecimal systemQuantity = balanceRepository.findByKey(scope)
                            .map(InventoryBalance::getQuantity)
                            .orElse(BigDecimal.ZERO);
                    BigDecimal variance = request.countedQuantity().subtract(systemQuantity);

                    return new StockAdjustmentLine(
                            null,
                            adjustmentId,
                            request.productId(),
                            request.productBatchId(),
                            request.productUnitId(),
                            systemQuantity,
                            request.countedQuantity(),
                            variance,
                            request.unitCost()
                    );
                })
                .toList();
    }

    private String lineKey(StockAdjustmentLine line) {
        return line.getProductId() + ":"
                + line.getProductBatchId() + ":"
                + line.getProductUnitId();
    }

    private void validateProductReferences(
            StockAdjustmentDto.LineRequest request,
            Long organizationId
    ) {
        if (!movementRepository.productExists(request.productId(), organizationId)) {
            throw new StockAdjustmentExceptions.ProductNotFound(request.productId());
        }
        if (!movementRepository.productUnitBelongsToProduct(
                request.productUnitId(),
                request.productId(),
                organizationId
        )) {
            throw new StockAdjustmentExceptions.ProductUnitNotFound(request.productUnitId());
        }
        if (request.productBatchId() != null
                && !movementRepository.productBatchBelongsToProduct(
                request.productBatchId(),
                request.productId(),
                organizationId
        )) {
            throw new StockAdjustmentExceptions.ProductBatchNotFound(request.productBatchId());
        }
    }

    private void ensureDraft(StockAdjustment adjustment) {
        if (!AdjustmentStatus.DRAFT.code().equals(adjustment.getStatus())) {
            throw new StockAdjustmentExceptions.InvalidState(
                    adjustment.getId(),
                    adjustment.getStatus()
            );
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long requiredUserId() {
        return CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("Authenticated user context is required"));
    }

    private String normalizeRequired(String value) {
        return value.trim();
    }

    private String toAuditJson(StockAdjustment adjustment) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", adjustment.getId());
        snapshot.put("warehouseId", adjustment.getWarehouseId());
        snapshot.put("adjustmentNo", adjustment.getAdjustmentNo());
        snapshot.put("reason", adjustment.getReason());
        snapshot.put("status", adjustment.getStatus());
        snapshot.put("approvedBy", adjustment.getApprovedBy());
        snapshot.put("version", adjustment.getVersion());
        snapshot.put("lineCount", adjustment.getLines().size());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize stock adjustment audit snapshot", exception);
        }
    }

    private StockAdjustmentDto.Response mapToResponse(StockAdjustment adjustment) {
        List<StockAdjustmentDto.LineResponse> lines = adjustment.getLines().stream()
                .map(line -> new StockAdjustmentDto.LineResponse(
                        line.getId(),
                        line.getProductId(),
                        line.getProductBatchId(),
                        line.getProductUnitId(),
                        line.getSystemQuantity(),
                        line.getCountedQuantity(),
                        line.getVarianceQuantity(),
                        line.getUnitCost()
                ))
                .toList();

        return new StockAdjustmentDto.Response(
                adjustment.getId(),
                adjustment.getStoreId(),
                adjustment.getWarehouseId(),
                adjustment.getAdjustmentNo(),
                adjustment.getReason(),
                adjustment.getStatus(),
                adjustment.getCreatedBy(),
                adjustment.getApprovedBy(),
                adjustment.getVersion(),
                adjustment.getCreatedAt(),
                adjustment.getUpdatedAt(),
                lines
        );
    }

}
