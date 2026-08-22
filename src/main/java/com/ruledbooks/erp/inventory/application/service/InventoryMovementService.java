package com.ruledbooks.erp.inventory.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.inventory.application.dto.InventoryDto;
import com.ruledbooks.erp.inventory.domain.exception.InventoryExceptions;
import com.ruledbooks.erp.inventory.domain.model.InventoryBalance;
import com.ruledbooks.erp.inventory.domain.model.InventoryMovement;
import com.ruledbooks.erp.inventory.domain.model.InventoryScope;
import com.ruledbooks.erp.inventory.domain.repository.InventoryBalanceRepository;
import com.ruledbooks.erp.inventory.domain.repository.InventoryMovementRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class InventoryMovementService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_BALANCE_UPDATE_RETRIES = 3;
    private static final Set<String> ALLOWED_MOVEMENT_TYPES =
            Set.of("IN", "OUT", "RETURN", "RECEIVED", "ADJUSTMENT", "TRANSFER", "SALE", "DAMAGE", "REVERSAL");

    private final InventoryMovementRepository movementRepository;
    private final InventoryBalanceRepository balanceRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public InventoryMovementService(
            InventoryMovementRepository movementRepository,
            InventoryBalanceRepository balanceRepository,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper
    ) {
        this.movementRepository = movementRepository;
        this.balanceRepository = balanceRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public InventoryDto.PostMovementResponse post(InventoryDto.CreateMovementRequest request) {
        Long organizationId = requiredOrganizationId();
        BigDecimal quantity = request.quantity();
        if (quantity == null || quantity.signum() == 0) {
            throw new InventoryExceptions.InvalidQuantity();
        }

        String movementType = normalizeRequired(request.movementType()).toUpperCase(Locale.ROOT);
        validateMovementType(movementType, quantity);
        String referenceType = normalizeRequired(request.referenceType()).toUpperCase(Locale.ROOT);
        String idempotencyKey = normalizeRequired(request.idempotencyKey());
        OffsetDateTime occurredAt = request.occurredAt() == null
                ? OffsetDateTime.now()
                : request.occurredAt();

        validateReferences(
                request.warehouseId(),
                request.productId(),
                request.productBatchId(),
                request.productUnitId(),
                organizationId
        );

        InventoryScope scope = movementRepository.findScope(
                        request.warehouseId(),
                        request.productId(),
                        request.productBatchId(),
                        request.productUnitId(),
                        organizationId
                )
                .orElseThrow(() -> new IllegalStateException("Unable to resolve inventory scope"));

        balanceRepository.lockScope(scope);
        movementRepository.lockIdempotencyKey(organizationId, idempotencyKey);
        InventoryMovement existing = movementRepository
                .findByIdempotencyKey(idempotencyKey, organizationId)
                .orElse(null);

        if (existing != null) {
            if (!matchesRequest(existing, request, movementType, referenceType, occurredAt)) {
                throw new InventoryExceptions.IdempotencyConflict(idempotencyKey);
            }

            InventoryBalance balance = balanceRepository.findByKey(scope)
                    .orElseThrow(() -> new IllegalStateException(
                            "Inventory balance is missing for an already-posted movement"
                    ));
            return new InventoryDto.PostMovementResponse(
                    mapToMovementResponse(existing),
                    mapToBalanceResponse(balance)
            );
        }

        InventoryBalance balance = applyDeltaWithRetry(scope, quantity);
        InventoryMovement movement = new InventoryMovement(
                null,
                organizationId,
                scope.storeId(),
                scope.warehouseId(),
                scope.productId(),
                scope.productBatchId(),
                scope.productUnitId(),
                movementType,
                quantity,
                request.unitCost(),
                referenceType,
                request.referenceId(),
                null,
                occurredAt,
                idempotencyKey,
                OffsetDateTime.now()
        );

        InventoryMovement saved = movementRepository.create(movement);
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "INVENTORY_MOVEMENT",
                saved.getId(),
                "CREATE",
                null,
                toMovementAuditJson(saved)
        );
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "INVENTORY_BALANCE",
                balance.getId(),
                "APPLY_MOVEMENT",
                null,
                toBalanceAuditJson(balance)
        );

        return new InventoryDto.PostMovementResponse(
                mapToMovementResponse(saved),
                mapToBalanceResponse(balance)
        );
    }

    @Transactional
    public InventoryDto.PostMovementResponse consumeReserved(InventoryDto.CreateMovementRequest request) {
        Long organizationId = requiredOrganizationId();
        BigDecimal requestedQuantity = request.quantity();
        if (requestedQuantity == null || requestedQuantity.signum() >= 0) {
            throw new InventoryExceptions.InvalidQuantity("Reserved SALE quantity must be negative");
        }
        String movementType = normalizeRequired(request.movementType()).toUpperCase(Locale.ROOT);
        if (!"SALE".equals(movementType)) {
            throw new InventoryExceptions.InvalidQuantity("Reserved stock can only be consumed by SALE movements");
        }
        String referenceType = normalizeRequired(request.referenceType()).toUpperCase(Locale.ROOT);
        String idempotencyKey = normalizeRequired(request.idempotencyKey());
        OffsetDateTime occurredAt = request.occurredAt() == null ? OffsetDateTime.now() : request.occurredAt();
        validateReferences(request.warehouseId(), request.productId(), request.productBatchId(),
                request.productUnitId(), organizationId);
        InventoryScope scope = movementRepository.findScope(request.warehouseId(), request.productId(),
                        request.productBatchId(), request.productUnitId(), organizationId)
                .orElseThrow(() -> new IllegalStateException("Unable to resolve inventory scope"));
        balanceRepository.lockScope(scope);
        movementRepository.lockIdempotencyKey(organizationId, idempotencyKey);
        InventoryMovement existing = movementRepository.findByIdempotencyKey(idempotencyKey, organizationId).orElse(null);
        if (existing != null) {
            if (!matchesRequest(existing, request, movementType, referenceType, occurredAt)) {
                throw new InventoryExceptions.IdempotencyConflict(idempotencyKey);
            }
            InventoryBalance balance = balanceRepository.findByKey(scope)
                    .orElseThrow(() -> new IllegalStateException("Inventory balance is missing for an existing movement"));
            return new InventoryDto.PostMovementResponse(mapToMovementResponse(existing), mapToBalanceResponse(balance));
        }

        InventoryBalance balance = balanceRepository.consumeReservedQuantity(scope, requestedQuantity.negate(),
                        scope.allowNegativeStock())
                .orElseThrow(() -> new InventoryExceptions.InsufficientStock(request.warehouseId(), request.productId()));
        InventoryMovement movement = new InventoryMovement(null, organizationId, scope.storeId(), scope.warehouseId(),
                scope.productId(), scope.productBatchId(), scope.productUnitId(), movementType, requestedQuantity,
                request.unitCost(), referenceType, request.referenceId(), null, occurredAt, idempotencyKey,
                OffsetDateTime.now());
        InventoryMovement saved = movementRepository.create(movement);
        auditLogWriter.write(organizationId, currentUserId(), "INVENTORY_MOVEMENT", saved.getId(), "CREATE", null,
                toMovementAuditJson(saved));
        auditLogWriter.write(organizationId, currentUserId(), "INVENTORY_BALANCE", balance.getId(), "CONSUME_RESERVATION",
                null, toBalanceAuditJson(balance));
        return new InventoryDto.PostMovementResponse(mapToMovementResponse(saved), mapToBalanceResponse(balance));
    }

    @Transactional
    public InventoryDto.BalanceResponse reserve(Long warehouseId, Long productId, Long productBatchId,
                                                 Long productUnitId, BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new InventoryExceptions.InvalidQuantity("Reservation quantity must be positive");
        }
        Long organizationId = requiredOrganizationId();
        InventoryScope scope = resolveScope(warehouseId, productId, productBatchId, productUnitId, organizationId);
        InventoryBalance balance = balanceRepository.changeReservedQuantity(scope, quantity, scope.allowNegativeStock())
                .orElseThrow(() -> new InventoryExceptions.InsufficientStock(warehouseId, productId));
        auditLogWriter.write(organizationId, currentUserId(), "INVENTORY_BALANCE", balance.getId(),
                "RESERVE", null, toBalanceAuditJson(balance));
        return mapToBalanceResponse(balance);
    }

    @Transactional
    public InventoryDto.BalanceResponse releaseReservation(Long warehouseId, Long productId, Long productBatchId,
                                                            Long productUnitId, BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new InventoryExceptions.InvalidQuantity("Release quantity must be positive");
        }
        Long organizationId = requiredOrganizationId();
        InventoryScope scope = resolveScope(warehouseId, productId, productBatchId, productUnitId, organizationId);
        InventoryBalance balance = balanceRepository.changeReservedQuantity(scope, quantity.negate(), scope.allowNegativeStock())
                .orElseThrow(() -> new IllegalStateException("Unable to release inventory reservation"));
        auditLogWriter.write(organizationId, currentUserId(), "INVENTORY_BALANCE", balance.getId(),
                "RELEASE_RESERVATION", null, toBalanceAuditJson(balance));
        return mapToBalanceResponse(balance);
    }

    @Transactional
    public InventoryDto.PostMovementResponse reverse(
            Long id,
            InventoryDto.ReversalRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        Long userId = currentUserId();
        movementRepository.lockMovement(id, organizationId);

        InventoryMovement original = movementRepository.findById(id, organizationId)
                .orElseThrow(() -> new InventoryExceptions.MovementNotFound(id));
        if (original.getReversalOfMovementId() != null
                || "REVERSAL".equals(original.getMovementType())) {
            throw new InventoryExceptions.InvalidReversal(
                    "A compensating reversal movement cannot be reversed"
            );
        }
        String idempotencyKey = normalizeRequired(request.idempotencyKey());
        OffsetDateTime occurredAt = request.occurredAt() == null
                ? OffsetDateTime.now()
                : request.occurredAt();
        movementRepository.lockIdempotencyKey(organizationId, idempotencyKey);

        InventoryMovement existing = movementRepository
                .findByIdempotencyKey(idempotencyKey, organizationId)
                .orElse(null);
        if (existing != null) {
            if (!Objects.equals(existing.getReversalOfMovementId(), id)) {
                throw new InventoryExceptions.IdempotencyConflict(idempotencyKey);
            }

            InventoryScope existingScope = movementRepository.findScope(
                            existing.getWarehouseId(),
                            existing.getProductId(),
                            existing.getProductBatchId(),
                            existing.getProductUnitId(),
                            organizationId
                    )
                    .orElseThrow(() -> new IllegalStateException(
                            "Unable to resolve inventory scope for an existing reversal"
                    ));
            balanceRepository.lockScope(existingScope);
            InventoryBalance balance = balanceRepository.findByKey(existingScope)
                    .orElseThrow(() -> new IllegalStateException(
                            "Inventory balance is missing for an existing reversal"
                    ));
            return new InventoryDto.PostMovementResponse(
                    mapToMovementResponse(existing),
                    mapToBalanceResponse(balance)
            );
        }

        if (movementRepository.findReversalOf(id, organizationId).isPresent()) {
            throw new InventoryExceptions.AlreadyReversed(id);
        }

        InventoryScope scope = movementRepository.findScope(
                        original.getWarehouseId(),
                        original.getProductId(),
                        original.getProductBatchId(),
                        original.getProductUnitId(),
                        organizationId
                )
                .orElseThrow(() -> new IllegalStateException(
                        "Unable to resolve inventory scope for movement " + id
                ));
        balanceRepository.lockScope(scope);

        BigDecimal compensatingQuantity = original.getQuantity().negate();
        InventoryBalance balance = applyDeltaWithRetry(scope, compensatingQuantity);
        InventoryMovement reversal = new InventoryMovement(
                null,
                original.getOrganizationId(),
                original.getStoreId(),
                original.getWarehouseId(),
                original.getProductId(),
                original.getProductBatchId(),
                original.getProductUnitId(),
                "REVERSAL",
                compensatingQuantity,
                original.getUnitCost(),
                "INVENTORY_MOVEMENT_REVERSAL",
                original.getId(),
                original.getId(),
                occurredAt,
                idempotencyKey,
                OffsetDateTime.now()
        );
        InventoryMovement saved = movementRepository.create(reversal);

        auditLogWriter.write(
                organizationId,
                userId,
                "INVENTORY_MOVEMENT",
                saved.getId(),
                "REVERSE",
                toMovementAuditJson(original),
                toMovementAuditJson(saved)
        );
        auditLogWriter.write(
                organizationId,
                userId,
                "INVENTORY_BALANCE",
                balance.getId(),
                "APPLY_REVERSAL",
                null,
                toBalanceAuditJson(balance)
        );

        return new InventoryDto.PostMovementResponse(
                mapToMovementResponse(saved),
                mapToBalanceResponse(balance)
        );
    }

    @Transactional(readOnly = true)
    public InventoryDto.MovementResponse get(Long id) {
        Long organizationId = requiredOrganizationId();
        return movementRepository.findById(id, organizationId)
                .map(this::mapToMovementResponse)
                .orElseThrow(() -> new InventoryExceptions.MovementNotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryDto.MovementResponse> list(
            Long warehouseId,
            Long productId,
            int page,
            int size
    ) {
        validatePage(page, size);
        Long organizationId = requiredOrganizationId();

        if (warehouseId != null && !movementRepository.warehouseExists(warehouseId, organizationId)) {
            throw new InventoryExceptions.WarehouseNotFound(warehouseId);
        }
        if (productId != null && !movementRepository.productExists(productId, organizationId)) {
            throw new InventoryExceptions.ProductNotFound(productId);
        }

        long totalElements = movementRepository.count(warehouseId, productId, organizationId);
        List<InventoryDto.MovementResponse> content = movementRepository
                .findAll(warehouseId, productId, organizationId, size, page * size)
                .stream()
                .map(this::mapToMovementResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    private InventoryBalance applyDeltaWithRetry(
            InventoryScope scope,
            BigDecimal delta
    ) {
        for (int attempt = 0; attempt < MAX_BALANCE_UPDATE_RETRIES; attempt++) {
            InventoryBalance current = balanceRepository.findByKey(scope).orElse(null);

            if (current == null) {
                if (!scope.allowNegativeStock() && delta.signum() < 0) {
                    throw new InventoryExceptions.InsufficientStock(
                            scope.warehouseId(),
                            scope.productId()
                    );
                }

                InventoryBalance initial = new InventoryBalance(
                        null,
                        scope.warehouseId(),
                        scope.productId(),
                        scope.productBatchId(),
                        scope.productUnitId(),
                        delta,
                        BigDecimal.ZERO,
                        0L,
                        OffsetDateTime.now()
                );
                InventoryBalance created = balanceRepository.create(initial).orElse(null);
                if (created != null) {
                    return created;
                }
                continue;
            }

            if (!scope.allowNegativeStock()
                    && current.getQuantity().add(delta).signum() < 0) {
                throw new InventoryExceptions.InsufficientStock(
                        scope.warehouseId(),
                        scope.productId()
                );
            }

            InventoryBalance updated = balanceRepository.applyDelta(
                    current,
                    delta,
                    scope.organizationId(),
                    current.getVersion(),
                    scope.allowNegativeStock()
            ).orElse(null);
            if (updated != null) {
                return updated;
            }
        }

        throw new InventoryExceptions.VersionConflict(scope.warehouseId());
    }

    private void validateMovementType(String movementType, BigDecimal quantity) {
        if (!ALLOWED_MOVEMENT_TYPES.contains(movementType)) {
            throw new InventoryExceptions.InvalidQuantity(
                    "Unsupported movement type: " + movementType
            );
        }
        if (("IN".equals(movementType)
                || "RETURN".equals(movementType)
                || "RECEIVED".equals(movementType))
                && quantity.signum() < 0) {
            throw new InventoryExceptions.InvalidQuantity(
                    movementType + " movements must have a positive quantity"
            );
        }
        if (("OUT".equals(movementType)
                || "SALE".equals(movementType)
                || "DAMAGE".equals(movementType))
                && quantity.signum() > 0) {
            throw new InventoryExceptions.InvalidQuantity(
                    movementType + " movements must have a negative quantity"
            );
        }
    }

    private InventoryScope resolveScope(Long warehouseId, Long productId, Long productBatchId,
                                        Long productUnitId, Long organizationId) {
        validateReferences(warehouseId, productId, productBatchId, productUnitId, organizationId);
        return movementRepository.findScope(warehouseId, productId, productBatchId, productUnitId, organizationId)
                .orElseThrow(() -> new IllegalStateException("Unable to resolve inventory scope"));
    }

    private void validateReferences(
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            Long organizationId
    ) {
        if (!movementRepository.warehouseExists(warehouseId, organizationId)) {
            throw new InventoryExceptions.WarehouseNotFound(warehouseId);
        }
        if (!movementRepository.productExists(productId, organizationId)) {
            throw new InventoryExceptions.ProductNotFound(productId);
        }
        if (!movementRepository.productUnitBelongsToProduct(productUnitId, productId, organizationId)) {
            throw new InventoryExceptions.ProductUnitNotFound(productUnitId);
        }
        if (productBatchId != null
                && !movementRepository.productBatchBelongsToProduct(productBatchId, productId, organizationId)) {
            throw new InventoryExceptions.ProductBatchNotFound(productBatchId);
        }
    }

    private boolean matchesRequest(
            InventoryMovement existing,
            InventoryDto.CreateMovementRequest request,
            String movementType,
            String referenceType,
            OffsetDateTime occurredAt
    ) {
        return Objects.equals(existing.getWarehouseId(), request.warehouseId())
                && Objects.equals(existing.getProductId(), request.productId())
                && Objects.equals(existing.getProductBatchId(), request.productBatchId())
                && Objects.equals(existing.getProductUnitId(), request.productUnitId())
                && Objects.equals(existing.getMovementType(), movementType)
                && existing.getQuantity().compareTo(request.quantity()) == 0
                && existing.getUnitCost().compareTo(request.unitCost()) == 0
                && Objects.equals(existing.getReferenceType(), referenceType)
                && Objects.equals(existing.getReferenceId(), request.referenceId())
                && (request.occurredAt() == null || existing.getOccurredAt().equals(occurredAt));
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String normalizeRequired(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Value must not be blank");
        }
        return value.trim();
    }

    private String toMovementAuditJson(InventoryMovement movement) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", movement.getId());
        snapshot.put("warehouseId", movement.getWarehouseId());
        snapshot.put("productId", movement.getProductId());
        snapshot.put("productBatchId", movement.getProductBatchId());
        snapshot.put("productUnitId", movement.getProductUnitId());
        snapshot.put("movementType", movement.getMovementType());
        snapshot.put("quantity", movement.getQuantity());
        snapshot.put("unitCost", movement.getUnitCost());
        snapshot.put("referenceType", movement.getReferenceType());
        snapshot.put("referenceId", movement.getReferenceId());
        snapshot.put("reversalOfMovementId", movement.getReversalOfMovementId());
        snapshot.put("idempotencyKey", movement.getIdempotencyKey());
        return serializeAuditSnapshot(snapshot);
    }

    private String toBalanceAuditJson(InventoryBalance balance) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", balance.getId());
        snapshot.put("warehouseId", balance.getWarehouseId());
        snapshot.put("productId", balance.getProductId());
        snapshot.put("productBatchId", balance.getProductBatchId());
        snapshot.put("productUnitId", balance.getProductUnitId());
        snapshot.put("quantity", balance.getQuantity());
        snapshot.put("reservedQuantity", balance.getReservedQuantity());
        snapshot.put("version", balance.getVersion());
        return serializeAuditSnapshot(snapshot);
    }

    private String serializeAuditSnapshot(Map<String, Object> snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize inventory audit snapshot", exception);
        }
    }

    private InventoryDto.MovementResponse mapToMovementResponse(InventoryMovement movement) {
        return new InventoryDto.MovementResponse(
                movement.getId(),
                movement.getOrganizationId(),
                movement.getStoreId(),
                movement.getWarehouseId(),
                movement.getProductId(),
                movement.getProductBatchId(),
                movement.getProductUnitId(),
                movement.getMovementType(),
                movement.getQuantity(),
                movement.getUnitCost(),
                movement.getReferenceType(),
                movement.getReferenceId(),
                movement.getReversalOfMovementId(),
                movement.getOccurredAt(),
                movement.getIdempotencyKey(),
                movement.getCreatedAt()
        );
    }

    private InventoryDto.BalanceResponse mapToBalanceResponse(InventoryBalance balance) {
        return new InventoryDto.BalanceResponse(
                balance.getId(),
                balance.getWarehouseId(),
                balance.getProductId(),
                balance.getProductBatchId(),
                balance.getProductUnitId(),
                balance.getQuantity(),
                balance.getReservedQuantity(),
                balance.getVersion(),
                balance.getUpdatedAt()
        );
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
