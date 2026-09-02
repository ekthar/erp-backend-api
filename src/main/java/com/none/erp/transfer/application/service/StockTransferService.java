package com.none.erp.transfer.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.inventory.domain.repository.InventoryMovementRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.transfer.application.dto.StockTransferDto;
import com.none.erp.shared.domain.status.StatusTransitions;
import com.none.erp.transfer.domain.exception.StockTransferExceptions;
import com.none.erp.transfer.domain.model.StockTransfer;
import com.none.erp.transfer.domain.model.StockTransferLine;
import com.none.erp.transfer.domain.model.StockTransferStatus;
import com.none.erp.transfer.domain.repository.StockTransferRepository;
import com.none.erp.transfer.event.InventoryTransferredEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class StockTransferService {


    private final StockTransferRepository transferRepository;
    private final InventoryMovementRepository movementRepository;
    private final InventoryMovementService inventoryMovementService;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final OutboxEventAppender outboxEventAppender;

    public StockTransferService(
            StockTransferRepository transferRepository,
            InventoryMovementRepository movementRepository,
            InventoryMovementService inventoryMovementService,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper,
            OutboxEventAppender outboxEventAppender
    ) {
        this.transferRepository = transferRepository;
        this.movementRepository = movementRepository;
        this.inventoryMovementService = inventoryMovementService;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.outboxEventAppender = outboxEventAppender;
    }

    @Transactional
    public StockTransferDto.Response create(StockTransferDto.CreateRequest request) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        WarehouseResolution resolution = validateWarehouses(
                request.fromWarehouseId(),
                request.toWarehouseId(),
                request.toStoreId(),
                organizationId
        );
        OffsetDateTime now = OffsetDateTime.now();
        StockTransfer draft = new StockTransfer(
                null,
                resolution.fromStoreId(),
                resolution.toStoreId(),
                request.fromWarehouseId(),
                request.toWarehouseId(),
                request.transferNo().trim().toUpperCase(Locale.ROOT),
                StockTransferStatus.DRAFT.code(),
                null,
                null,
                0L,
                now,
                now,
                List.of()
        );
        StockTransfer saved = transferRepository.create(draft)
                .orElseThrow(() -> new IllegalStateException("Stock transfer was not created"));
        List<StockTransferLine> lines = prepareLines(
                saved.getId(),
                request.lines(),
                organizationId
        );
        transferRepository.replaceDraftLines(saved.getId(), organizationId, lines);
        StockTransfer complete = transferRepository.findById(saved.getId(), organizationId)
                .orElseThrow(() -> new StockTransferExceptions.NotFound(saved.getId()));

        auditLogWriter.write(
                organizationId,
                userId,
                "STOCK_TRANSFER",
                complete.getId(),
                ActionType.CREATE.name(),
                null,
                toAuditJson(complete)
        );
        return mapToResponse(complete);
    }

    @Transactional(readOnly = true)
    public StockTransferDto.Response get(Long id) {
        Long organizationId = effectiveOrganizationId();
        return transferRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new StockTransferExceptions.NotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<StockTransferDto.Response> list(int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        long totalElements = transferRepository.count(organizationId);
        List<StockTransferDto.Response> content = transferRepository
                .findAll(organizationId, size, page * size)
                .stream()
                .map(this::mapToResponse)
                .toList();
        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public StockTransferDto.Response update(
            Long id,
            StockTransferDto.UpdateRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        StockTransfer existing = transferRepository.findById(id, organizationId)
                .orElseThrow(() -> new StockTransferExceptions.NotFound(id));
        requireStatus(existing, StockTransferStatus.DRAFT);
        List<StockTransferLine> lines = prepareLines(id, request.lines(), organizationId);

        transferRepository.updateDraft(existing, organizationId, request.expectedVersion())
                .orElseThrow(() -> new StockTransferExceptions.VersionConflict(id));
        transferRepository.replaceDraftLines(id, organizationId, lines);
        StockTransfer saved = transferRepository.findById(id, organizationId)
                .orElseThrow(() -> new StockTransferExceptions.NotFound(id));

        auditLogWriter.write(
                organizationId,
                userId,
                "STOCK_TRANSFER",
                saved.getId(),
                ActionType.UPDATE.name(),
                toAuditJson(existing),
                toAuditJson(saved)
        );
        return mapToResponse(saved);
    }

    @Transactional
    public StockTransferDto.Response ship(
            Long id,
            StockTransferDto.LifecycleRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        StockTransfer existing = transferRepository.findById(id, organizationId)
                .orElseThrow(() -> new StockTransferExceptions.NotFound(id));
        requireTransition(existing, StockTransferStatus.SHIPPED);

        StockTransfer shipped = transferRepository.markShipped(
                        id,
                        organizationId,
                        request.expectedVersion(),
                        OffsetDateTime.now()
                )
                .orElseThrow(() -> new StockTransferExceptions.VersionConflict(id));

        // Process lines in a fixed scope order (product/batch/unit) so opposite-direction
        // transfers acquire the per-scope inventory locks in the same order and cannot
        // deadlock against each other.
        List<StockTransferLine> orderedLines = shipped.getLines().stream()
                .sorted(Comparator.comparing(this::lineKey))
                .toList();
        for (StockTransferLine line : orderedLines) {
            inventoryMovementService.postForWorkflow(new InventoryDto.CreateMovementRequest(
                    shipped.getFromWarehouseId(),
                    line.getProductId(),
                    line.getProductBatchId(),
                    line.getProductUnitId(),
                    "TRANSFER",
                    line.getQuantity().negate(),
                    BigDecimal.ZERO,
                    "STOCK_TRANSFER",
                    shipped.getId(),
                    OffsetDateTime.now(),
                    "transfer:" + shipped.getId() + ":line:" + line.getId() + ":OUT"
            ), organizationId);
        }

        auditLogWriter.write(
                organizationId,
                userId,
                "STOCK_TRANSFER",
                shipped.getId(),
                ActionType.SHIP.name(),
                toAuditJson(existing),
                toAuditJson(shipped)
        );
        return mapToResponse(shipped);
    }

    @Transactional
    public StockTransferDto.Response receive(
            Long id,
            StockTransferDto.LifecycleRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        Long userId = requiredUserId();
        StockTransfer existing = transferRepository.findById(id, organizationId)
                .orElseThrow(() -> new StockTransferExceptions.NotFound(id));
        requireTransition(existing, StockTransferStatus.RECEIVED);

        StockTransfer received = transferRepository.markReceived(
                        id,
                        organizationId,
                        request.expectedVersion(),
                        OffsetDateTime.now()
                )
                .orElseThrow(() -> new StockTransferExceptions.VersionConflict(id));

        // Same fixed scope order as ship() so the IN leg cannot deadlock against an
        // opposite-direction transfer's OUT leg.
        List<StockTransferLine> orderedLines = received.getLines().stream()
                .sorted(Comparator.comparing(this::lineKey))
                .toList();
        for (StockTransferLine line : orderedLines) {
            inventoryMovementService.postForWorkflow(new InventoryDto.CreateMovementRequest(
                    received.getToWarehouseId(),
                    line.getProductId(),
                    line.getProductBatchId(),
                    line.getProductUnitId(),
                    "TRANSFER",
                    line.getQuantity(),
                    BigDecimal.ZERO,
                    "STOCK_TRANSFER",
                    received.getId(),
                    OffsetDateTime.now(),
                    "transfer:" + received.getId() + ":line:" + line.getId() + ":IN"
            ), organizationId);
        }

        auditLogWriter.write(
                organizationId,
                userId,
                "STOCK_TRANSFER",
                received.getId(),
                ActionType.RECEIVE.name(),
                toAuditJson(existing),
                toAuditJson(received)
        );

        List<InventoryTransferredEvent.Line> eventLines = received.getLines().stream()
                .map(line -> new InventoryTransferredEvent.Line(
                        line.getProductId(), line.getProductBatchId(), line.getProductUnitId(), line.getQuantity()))
                .toList();
        outboxEventAppender.append(new InventoryTransferredEvent(
                organizationId, received.getId(), received.getStoreId(), received.getToStoreId(),
                received.getFromWarehouseId(), received.getToWarehouseId(), received.getTransferNo(),
                eventLines, OffsetDateTime.now()));
        return mapToResponse(received);
    }

    /** Deterministic scope key used to sort line processing before lock acquisition. */
    private String lineKey(StockTransferLine line) {
        return line.getProductId() + ":"
                + line.getProductBatchId() + ":"
                + line.getProductUnitId();
    }

    private WarehouseResolution validateWarehouses(
            Long fromWarehouseId,
            Long toWarehouseId,
            Long requestedToStoreId,
            Long organizationId
    ) {
        if (fromWarehouseId.equals(toWarehouseId)) {
            throw new StockTransferExceptions.SameWarehouse();
        }
        Long fromStoreId = transferRepository.findStoreIdForWarehouse(fromWarehouseId, organizationId);
        if (fromStoreId == null) {
            throw new StockTransferExceptions.WarehouseNotFound(fromWarehouseId);
        }
        Long toStoreId = transferRepository.findStoreIdForWarehouse(toWarehouseId, organizationId);
        if (toStoreId == null) {
            throw new StockTransferExceptions.WarehouseNotFound(toWarehouseId);
        }
        if (requestedToStoreId == null) {
            // Legacy intra-branch mode: both warehouses must belong to the same store.
            if (!fromStoreId.equals(toStoreId)) {
                throw new StockTransferExceptions.DifferentStores();
            }
            return new WarehouseResolution(fromStoreId, toStoreId);
        }
        // Explicit branch-to-branch mode: the destination warehouse must belong to the
        // requested destination branch, which must differ from the source branch.
        if (!requestedToStoreId.equals(toStoreId)) {
            throw new StockTransferExceptions.DestinationStoreMismatch(toWarehouseId, requestedToStoreId);
        }
        if (requestedToStoreId.equals(fromStoreId)) {
            throw new StockTransferExceptions.BranchTransferSameStore();
        }
        return new WarehouseResolution(fromStoreId, requestedToStoreId);
    }

    private record WarehouseResolution(Long fromStoreId, Long toStoreId) {
    }

    private List<StockTransferLine> prepareLines(
            Long transferId,
            List<StockTransferDto.LineRequest> requests,
            Long organizationId
    ) {
        Set<String> keys = new HashSet<>();
        return requests.stream()
                .map(request -> {
                    String key = request.productId() + ":"
                            + request.productBatchId() + ":"
                            + request.productUnitId();
                    if (!keys.add(key)) {
                        throw new IllegalArgumentException("Duplicate transfer line: " + key);
                    }
                    if (!movementRepository.productExists(request.productId(), organizationId)) {
                        throw new StockTransferExceptions.ProductNotFound(request.productId());
                    }
                    if (!movementRepository.productUnitBelongsToProduct(
                            request.productUnitId(),
                            request.productId(),
                            organizationId
                    )) {
                        throw new StockTransferExceptions.ProductUnitNotFound(request.productUnitId());
                    }
                    if (request.productBatchId() != null
                            && !movementRepository.productBatchBelongsToProduct(
                            request.productBatchId(),
                            request.productId(),
                            organizationId
                    )) {
                        throw new StockTransferExceptions.ProductBatchNotFound(request.productBatchId());
                    }
                    return new StockTransferLine(
                            null,
                            transferId,
                            request.productId(),
                            request.productBatchId(),
                            request.productUnitId(),
                            request.quantity()
                    );
                })
                .toList();
    }

    private void requireStatus(StockTransfer transfer, StockTransferStatus expected) {
        if (StockTransferStatus.fromCode(transfer.getStatus()) != expected) {
            throw new StockTransferExceptions.InvalidState(
                    transfer.getId(),
                    transfer.getStatus()
            );
        }
    }

    private void requireTransition(StockTransfer transfer, StockTransferStatus next) {
        StatusTransitions.require(
                StockTransferStatus.fromCode(transfer.getStatus()),
                next,
                () -> new StockTransferExceptions.InvalidState(transfer.getId(), transfer.getStatus())
        );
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

    private String toAuditJson(StockTransfer transfer) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", transfer.getId());
        snapshot.put("storeId", transfer.getStoreId());
        snapshot.put("toStoreId", transfer.getToStoreId());
        snapshot.put("fromWarehouseId", transfer.getFromWarehouseId());
        snapshot.put("toWarehouseId", transfer.getToWarehouseId());
        snapshot.put("transferNo", transfer.getTransferNo());
        snapshot.put("status", transfer.getStatus());
        snapshot.put("version", transfer.getVersion());
        snapshot.put("lineCount", transfer.getLines().size());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize stock transfer audit snapshot", exception);
        }
    }

    private StockTransferDto.Response mapToResponse(StockTransfer transfer) {
        List<StockTransferDto.LineResponse> lines = transfer.getLines().stream()
                .map(line -> new StockTransferDto.LineResponse(
                        line.getId(),
                        line.getProductId(),
                        line.getProductBatchId(),
                        line.getProductUnitId(),
                        line.getQuantity()
                ))
                .toList();

        return new StockTransferDto.Response(
                transfer.getId(),
                transfer.getStoreId(),
                transfer.getToStoreId(),
                transfer.getFromWarehouseId(),
                transfer.getToWarehouseId(),
                transfer.getTransferNo(),
                transfer.getStatus(),
                transfer.getShippedAt(),
                transfer.getReceivedAt(),
                transfer.getVersion(),
                transfer.getCreatedAt(),
                transfer.getUpdatedAt(),
                lines
        );
    }

}
