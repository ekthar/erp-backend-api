package com.none.erp.barcode.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.barcode.application.dto.BarcodeDto;
import com.none.erp.barcode.domain.exception.BarcodeExceptions;
import com.none.erp.barcode.domain.model.Barcode;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.cache.ProductLookupCache;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BarcodeService {

    private static final int AUTO_BARCODE_RETRY_LIMIT = 5;

    private final BarcodeRepository barcodeRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final ProductLookupCache productLookupCache;

    public BarcodeService(
            BarcodeRepository barcodeRepository,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper,
            ProductLookupCache productLookupCache
    ) {
        this.barcodeRepository = barcodeRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.productLookupCache = productLookupCache;
    }

    @Transactional
    public BarcodeDto.BarcodeResponse ensureAutoBarcode(Long productId) {
        Long organizationId = requiredOrganizationId();
        requireProduct(productId, organizationId);

        BarcodeDto.BarcodeResponse response = barcodeRepository
                .findByProductIdAndKind(productId, organizationId, "AUTO")
                .map(this::mapToResponse)
                .orElseGet(() -> createAutoBarcode(productId, organizationId));
        // Auto-barcode creation (also fires from product create) may add a scannable
        // barcode: invalidate the org-scoped read-through lookup cache.
        productLookupCache.bumpVersion(organizationId);
        return response;
    }

    @Transactional(readOnly = true)
    public List<BarcodeDto.BarcodeResponse> getProductBarcodes(Long productId) {
        Long organizationId = effectiveOrganizationId();
        requireProduct(productId, organizationId);

        return barcodeRepository.findByProductId(productId, organizationId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional
    public List<BarcodeDto.BarcodeResponse> replaceManualBarcode(
            Long productId,
            BarcodeDto.ManualBarcodeRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        requireProduct(productId, organizationId);

        String manualBarcode = normalizeNullable(request.barcode());
        Barcode existing = barcodeRepository
                .findByProductIdAndKind(productId, organizationId, "MANUAL")
                .orElse(null);

        if (manualBarcode == null) {
            removeManualBarcode(productId, organizationId, request, existing);
        } else if (existing == null) {
            Barcode created = barcodeRepository.create(
                    productId,
                    manualBarcode,
                    "MANUAL",
                    "MANUAL",
                    false,
                    OffsetDateTime.now()
            );
            writeAudit(organizationId, productId, "CREATE_MANUAL", null, created);
        } else {
            if (request.expectedVersion() == null) {
                throw new BarcodeExceptions.VersionConflict(productId);
            }

            Barcode updated = barcodeRepository.updateManual(
                            productId,
                            organizationId,
                            manualBarcode,
                            request.expectedVersion(),
                            OffsetDateTime.now()
                    )
                    .orElseThrow(() -> new BarcodeExceptions.VersionConflict(productId));
            writeAudit(organizationId, productId, "UPDATE_MANUAL", existing, updated);
        }

        // Any manual-barcode write may change the POS lookup payload: invalidate the
        // org-scoped read-through cache (version-key bump; fail-open on Redis errors).
        productLookupCache.bumpVersion(organizationId);

        return getProductBarcodes(productId);
    }

    @Transactional(readOnly = true)
    public BarcodeDto.BarcodeLookupResponse lookup(String barcode) {
        Long organizationId = effectiveOrganizationId();
        String normalizedBarcode = normalizeRequired(barcode);

        Barcode found = barcodeRepository
                .findByValueAndOrganizationId(normalizedBarcode, organizationId)
                .orElseThrow(() -> new BarcodeExceptions.LookupNotFound(normalizedBarcode));

        // Enrich the lookup with the full product payload so cart/POS product search can
        // render the product without a second round-trip.
        BarcodeDto.ProductPayload product = barcodeRepository
                .findProductSummary(found.getProductId(), organizationId)
                .map(summary -> new BarcodeDto.ProductPayload(
                        found.getProductId(), summary.sku(), summary.name()))
                .orElseGet(() -> new BarcodeDto.ProductPayload(found.getProductId(), null, null));

        return new BarcodeDto.BarcodeLookupResponse(
                found.getProductId(),
                found.getVariantId(),
                found.getProductUnitId(),
                found.getBarcode(),
                found.getKind(),
                found.getBarcodeType(),
                found.isPrimary(),
                product
        );
    }

    private BarcodeDto.BarcodeResponse createAutoBarcode(
            Long productId,
            Long organizationId
    ) {
        BarcodeExceptions.AlreadyExists lastCollision = null;

        for (int attempt = 0; attempt < AUTO_BARCODE_RETRY_LIMIT; attempt++) {
            String generatedBarcode = barcodeRepository.nextAutoBarcode();

            try {
                Barcode created = barcodeRepository.create(
                        productId,
                        generatedBarcode,
                        "AUTO",
                        "AUTO",
                        true,
                        OffsetDateTime.now()
                );
                writeAudit(organizationId, productId, "CREATE_AUTO", null, created);
                return mapToResponse(created);
            } catch (BarcodeExceptions.AlreadyExists exception) {
                Barcode existing = barcodeRepository
                        .findByProductIdAndKind(productId, organizationId, "AUTO")
                        .orElse(null);
                if (existing != null) {
                    return mapToResponse(existing);
                }
                lastCollision = exception;
            }
        }

        // Reaching this point means every attempt collided (an AlreadyExists was recorded),
        // so rethrow the last collision.
        throw lastCollision;
    }

    private void removeManualBarcode(
            Long productId,
            Long organizationId,
            BarcodeDto.ManualBarcodeRequest request,
            Barcode existing
    ) {
        if (existing == null) {
            return;
        }
        if (request.expectedVersion() == null) {
            throw new BarcodeExceptions.VersionConflict(productId);
        }

        boolean deleted = barcodeRepository.deleteManual(
                productId,
                organizationId,
                request.expectedVersion()
        );
        if (!deleted) {
            throw new BarcodeExceptions.VersionConflict(productId);
        }

        writeAudit(organizationId, productId, "DELETE_MANUAL", existing, null);
    }

    private void requireProduct(Long productId, Long organizationId) {
        if (!barcodeRepository.productExists(productId, organizationId)) {
            throw new BarcodeExceptions.ProductNotFound(productId);
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private String normalizeRequired(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Barcode must not be blank");
        }
        return value.trim();
    }

    private String normalizeNullable(String value) {
        if (value == null) {
            return null;
        }

        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private void writeAudit(
            Long organizationId,
            Long productId,
            String action,
            Barcode before,
            Barcode after
    ) {
        auditLogWriter.write(
                organizationId,
                CurrentUserContext.getCurrentUserId().orElse(null),
                "PRODUCT_BARCODE",
                productId,
                action,
                toAuditJson(before),
                toAuditJson(after)
        );
    }

    private String toAuditJson(Barcode barcode) {
        if (barcode == null) {
            return null;
        }

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", barcode.getId());
        snapshot.put("productId", barcode.getProductId());
        snapshot.put("barcode", barcode.getBarcode());
        snapshot.put("kind", barcode.getKind());
        snapshot.put("barcodeType", barcode.getBarcodeType());
        snapshot.put("primary", barcode.isPrimary());
        snapshot.put("version", barcode.getVersion());

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize barcode audit snapshot", exception);
        }
    }

    private BarcodeDto.BarcodeResponse mapToResponse(Barcode barcode) {
        return new BarcodeDto.BarcodeResponse(
                barcode.getId(),
                barcode.getProductId(),
                barcode.getBarcode(),
                barcode.getKind(),
                barcode.getBarcodeType(),
                barcode.isPrimary(),
                barcode.getVersion(),
                barcode.getCreatedAt()
        );
    }
}
