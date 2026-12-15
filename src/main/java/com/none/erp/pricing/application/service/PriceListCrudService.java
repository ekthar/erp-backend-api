package com.none.erp.pricing.application.service;

import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.pricing.application.dto.PricingDto;
import com.none.erp.pricing.domain.exception.PricingExceptions;
import com.none.erp.pricing.domain.model.PricingModels.PriceItem;
import com.none.erp.pricing.domain.model.PricingModels.PriceList;
import com.none.erp.pricing.domain.repository.PricingRepository;
import com.none.erp.pricing.event.PriceChangedEvent;
import com.none.erp.product.contract.ProductContract;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Single responsibility: CRUD lifecycle of price lists and their items (create/read/list/
 * update, item scope-uniqueness validation, org-scoped target validation) plus the audit
 * trail and {@link PriceChangedEvent} outbox append for item price changes. Knows nothing
 * about cart calculation or promotions — see {@link PricingOrchestrationService}.
 */
@Service
public class PriceListCrudService {

    private final PricingRepository repository;
    private final ProductContract productContract;
    private final AuditLogWriter auditLogWriter;
    private final OutboxEventAppender outboxEventAppender;

    public PriceListCrudService(
            PricingRepository repository,
            ProductContract productContract,
            AuditLogWriter auditLogWriter,
            OutboxEventAppender outboxEventAppender) {
        this.repository = repository;
        this.productContract = productContract;
        this.auditLogWriter = auditLogWriter;
        this.outboxEventAppender = outboxEventAppender;
    }

    @Transactional
    public PricingDto.PriceListResponse createPriceList(PricingDto.CreatePriceListRequest request) {
        Long organizationId = PricingContext.organizationId();
        validateDates(request.validFrom(), request.validTo());
        String code = uppercase(request.code());
        String currency = uppercase(request.currency());

        if (request.storeId() != null
                && !repository.storeBelongsToOrganization(organizationId, request.storeId())) {
            throw new PricingExceptions.NotFound("Store", request.storeId());
        }
        if (repository.priceListCodeExists(organizationId, code, null)) {
            throw new PricingExceptions.Conflict("Price list code already exists: " + code);
        }

        OffsetDateTime now = OffsetDateTime.now();
        PriceList saved = repository.createPriceList(new PriceList(
                null,
                organizationId,
                request.storeId(),
                code,
                request.name().trim(),
                currency,
                request.taxInclusive(),
                request.validFrom(),
                request.validTo(),
                true,
                0L,
                now,
                now,
                List.of()));
        auditLogWriter.write(
                organizationId,
                PricingContext.currentUserId(),
                "PRICE_LIST",
                saved.id(),
                ActionType.CREATE.name(),
                null,
                saved.toString());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PricingDto.PriceListResponse getPriceList(Long id) {
        return toResponse(loadPriceList(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<PricingDto.PriceListResponse> listPriceLists(int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = PricingContext.effectiveOrganizationId();
        return PageResponse.of(
                repository.findPriceLists(organizationId, size, page * size).stream()
                        .map(this::toResponse)
                        .toList(),
                page,
                size,
                repository.countPriceLists(organizationId));
    }

    @Transactional
    public PricingDto.PriceListResponse updatePriceList(
            Long id,
            PricingDto.UpdatePriceListRequest request) {
        Long organizationId = PricingContext.organizationId();
        PriceList existing = loadPriceList(id);
        validateDates(request.validFrom(), request.validTo());

        PriceList changed = new PriceList(
                id,
                organizationId,
                existing.storeId(),
                existing.code(),
                request.name().trim(),
                uppercase(request.currency()),
                request.taxInclusive(),
                request.validFrom(),
                request.validTo(),
                request.active(),
                existing.version(),
                existing.createdAt(),
                OffsetDateTime.now(),
                existing.items());
        PriceList saved = repository.updatePriceList(changed, request.expectedVersion())
                .orElseThrow(() -> new PricingExceptions.VersionConflict(id));
        auditLogWriter.write(
                organizationId,
                PricingContext.currentUserId(),
                "PRICE_LIST",
                id,
                ActionType.UPDATE.name(),
                existing.toString(),
                saved.toString());
        return toResponse(saved);
    }

    @Transactional
    public PricingDto.PriceItemResponse addItem(
            Long priceListId,
            PricingDto.AddPriceItemRequest request) {
        Long organizationId = PricingContext.organizationId();
        loadPriceList(priceListId);
        BigDecimal minimumQuantity = PricingMath.scaleQuantity(request.minQty());
        BigDecimal maximumQuantity = request.maxQty() == null
                ? null
                : PricingMath.scaleQuantity(request.maxQty());
        validateQuantityRange(minimumQuantity, maximumQuantity);
        validateItemTargets(
                organizationId,
                request.productId(),
                request.productVariantId(),
                request.productUnitId(),
                request.productBatchId());

        if (repository.itemScopeExists(
                organizationId,
                priceListId,
                request.productId(),
                request.productVariantId(),
                request.productUnitId(),
                request.productBatchId(),
                minimumQuantity,
                null)) {
            throw new PricingExceptions.Conflict(
                    "An item with the same price scope and minimum quantity already exists");
        }

        OffsetDateTime now = OffsetDateTime.now();
        PriceItem saved = repository.createItem(organizationId, new PriceItem(
                null,
                priceListId,
                request.productId(),
                request.productVariantId(),
                request.productUnitId(),
                request.productBatchId(),
                PricingMath.money(request.price()),
                minimumQuantity,
                maximumQuantity,
                0L,
                now,
                now));
        auditLogWriter.write(
                organizationId,
                PricingContext.currentUserId(),
                "PRICE_LIST_ITEM",
                saved.id(),
                ActionType.CREATE.name(),
                null,
                saved.toString());
        return toItemResponse(saved);
    }

    @Transactional
    public PricingDto.PriceItemResponse updateItem(
            Long priceListId,
            Long itemId,
            PricingDto.UpdatePriceItemRequest request) {
        Long organizationId = PricingContext.organizationId();
        PriceList priceList = loadPriceList(priceListId);
        PriceItem existing = priceList.items().stream()
                .filter(item -> item.id().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new PricingExceptions.NotFound("Price list item", itemId));

        BigDecimal minimumQuantity = PricingMath.scaleQuantity(request.minQty());
        BigDecimal maximumQuantity = request.maxQty() == null
                ? null
                : PricingMath.scaleQuantity(request.maxQty());
        validateQuantityRange(minimumQuantity, maximumQuantity);

        if (repository.itemScopeExists(
                organizationId,
                priceListId,
                existing.productId(),
                existing.productVariantId(),
                existing.productUnitId(),
                existing.productBatchId(),
                minimumQuantity,
                itemId)) {
            throw new PricingExceptions.Conflict(
                    "An item with the same price scope and minimum quantity already exists");
        }

        PriceItem changed = new PriceItem(
                itemId,
                priceListId,
                existing.productId(),
                existing.productVariantId(),
                existing.productUnitId(),
                existing.productBatchId(),
                PricingMath.money(request.price()),
                minimumQuantity,
                maximumQuantity,
                existing.version(),
                existing.createdAt(),
                OffsetDateTime.now());
        PriceItem saved = repository.updateItem(
                        organizationId,
                        changed,
                        request.expectedVersion())
                .orElseThrow(() -> new PricingExceptions.VersionConflict(itemId));
        outboxEventAppender.append(new PriceChangedEvent(
                organizationId, saved.id(), saved.priceListId(), saved.productId(), saved.productVariantId(),
                saved.productUnitId(), saved.productBatchId(), existing.price(), saved.price(),
                saved.minQty(), saved.maxQty(), OffsetDateTime.now()));
        return toItemResponse(saved);
    }

    private PriceList loadPriceList(Long id) {
        return repository.findPriceList(PricingContext.effectiveOrganizationId(), id)
                .orElseThrow(() -> new PricingExceptions.NotFound("Price list", id));
    }

    /**
     * Org-validates price item targets: the product must belong to the caller's
     * organization and the variant/unit/batch must belong to that product.
     */
    private void validateItemTargets(
            Long organizationId,
            Long productId,
            Long variantId,
            Long unitId,
            Long batchId) {
        if (productContract == null) {
            return;
        }
        if (!productContract.existsInOrganization(organizationId, productId)) {
            throw new IllegalArgumentException(
                    "Product " + productId + " was not found in your organization");
        }
        if (!productContract.productUnitBelongsToProduct(organizationId, productId, unitId)) {
            throw new IllegalArgumentException(
                    "Product unit " + unitId + " does not belong to product " + productId);
        }
        if (variantId != null
                && !repository.productVariantBelongsToProduct(organizationId, productId, variantId)) {
            throw new IllegalArgumentException(
                    "Product variant " + variantId + " does not belong to product " + productId);
        }
        if (batchId != null
                && !repository.productBatchBelongsToProduct(organizationId, productId, batchId)) {
            throw new IllegalArgumentException(
                    "Product batch " + batchId + " does not belong to product " + productId);
        }
    }

    private void validateDates(OffsetDateTime from, OffsetDateTime to) {
        if (from != null && to != null && !to.isAfter(from)) {
            throw new PricingExceptions.Conflict("validTo must be after validFrom");
        }
    }

    private void validateQuantityRange(BigDecimal minimum, BigDecimal maximum) {
        if (maximum != null && maximum.compareTo(minimum) < 0) {
            throw new PricingExceptions.Conflict(
                    "maxQty must be greater than or equal to minQty");
        }
    }

    private String uppercase(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private PricingDto.PriceListResponse toResponse(PriceList priceList) {
        return new PricingDto.PriceListResponse(
                priceList.id(),
                priceList.organizationId(),
                priceList.storeId(),
                priceList.code(),
                priceList.name(),
                priceList.currency(),
                priceList.taxInclusive(),
                priceList.validFrom(),
                priceList.validTo(),
                priceList.active(),
                priceList.version(),
                priceList.createdAt(),
                priceList.updatedAt(),
                priceList.items().stream().map(this::toItemResponse).toList());
    }

    private PricingDto.PriceItemResponse toItemResponse(PriceItem item) {
        return new PricingDto.PriceItemResponse(
                item.id(),
                item.priceListId(),
                item.productId(),
                item.productVariantId(),
                item.productUnitId(),
                item.productBatchId(),
                item.price(),
                item.minQty(),
                item.maxQty(),
                item.version(),
                item.createdAt(),
                item.updatedAt());
    }
}
