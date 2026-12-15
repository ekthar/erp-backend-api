package com.none.erp.sale.application.service;

import com.none.erp.inventory.domain.repository.InventoryMovementRepository;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.model.RegisterSessionStatus;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.PaymentAllocationStatus;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import com.none.erp.sale.domain.model.SaleTax;
import com.none.erp.sale.domain.repository.SalePriceRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Single responsibility: all pre-flight validations for the sale lifecycle — register
 * session/register/store consistency, product line reference integrity, backend selling
 * price freshness (draft and stored), payment allocation coverage, and reconciliation of
 * client-supplied totals against the server-authoritative tax computation. Performs no
 * writes and owns no persistence beyond the read lookups it validates against.
 */
@Service
public class SaleValidationService {

    private final RegisterSessionRepository sessionRepository;
    private final InventoryMovementRepository movementRepository;
    private final SalePriceRepository salePriceRepository;

    public SaleValidationService(
            RegisterSessionRepository sessionRepository,
            InventoryMovementRepository movementRepository,
            SalePriceRepository salePriceRepository) {
        this.sessionRepository = sessionRepository;
        this.movementRepository = movementRepository;
        this.salePriceRepository = salePriceRepository;
    }

    RegisterSession validateSession(Long storeId, Long registerId, Long sessionId, LocalDate businessDate) {
        RegisterSession session = sessionRepository.findByIdAndStoreId(sessionId, storeId)
                .orElseThrow(() -> new SaleExceptions.SessionNotFound(sessionId));
        if (!registerId.equals(session.getRegisterId())) {
            throw new SaleExceptions.Conflict("Register session does not belong to register " + registerId);
        }
        if (!RegisterSessionStatus.fromCode(session.getStatus()).isOpen()) {
            throw new SaleExceptions.SessionClosed(sessionId);
        }
        if (businessDate != null && !businessDate.equals(session.getBusinessDate())) {
            throw new SaleExceptions.Conflict("Sale business date does not match register session");
        }
        return session;
    }

    /** The register bound to the session must have an inventory warehouse for stock movements. */
    Long requireWarehouseId(RegisterSession session) {
        Long warehouseId = session.getRegister().getWarehouseId();
        if (warehouseId == null) {
            throw new SaleExceptions.Conflict("Register has no inventory warehouse configured");
        }
        return warehouseId;
    }

    void validateLineReferences(List<SaleLine> lines, Long organizationId) {
        for (SaleLine line : lines) {
            if (!movementRepository.productExists(line.getProductId(), organizationId)) {
                throw new SaleExceptions.InvalidLine("Product not found: " + line.getProductId());
            }
            if (!movementRepository.productUnitBelongsToProduct(line.getProductUnitId(), line.getProductId(), organizationId)) {
                throw new SaleExceptions.InvalidLine("Product unit does not belong to product: " + line.getProductUnitId());
            }
            if (line.getProductBatchId() != null
                    && !movementRepository.productBatchBelongsToProduct(line.getProductBatchId(), line.getProductId(), organizationId)) {
                throw new SaleExceptions.InvalidLine("Product batch does not belong to product: " + line.getProductBatchId());
            }
        }
    }

    void validateDraftPrices(SaleDto.CreateSaleRequest request, Long organizationId) {
        for (SaleDto.CreateSaleLineRequest line : request.lines()) {
            BigDecimal current = salePriceRepository.findCurrentPrice(
                    organizationId, request.storeId(), request.registerId(), line.productId(),
                    line.productUnitId(), line.productBatchId(), line.quantity()
            ).orElseThrow(() -> new SaleExceptions.Conflict(
                    "No active backend selling price exists for product " + line.productId()));
            if (current.compareTo(line.unitPrice()) != 0) {
                throw new SaleExceptions.StalePrice(line.productId(), line.unitPrice(), current);
            }
        }
    }

    void validateStoredPrices(Sale sale, Long organizationId) {
        for (SaleLine line : sale.getLines()) {
            BigDecimal current = salePriceRepository.findCurrentPrice(
                    organizationId, sale.getStoreId(), sale.getRegisterId(), line.getProductId(),
                    line.getProductUnitId(), line.getProductBatchId(), line.getQuantity()
            ).orElseThrow(() -> new SaleExceptions.Conflict(
                    "No active backend selling price exists for product " + line.getProductId()));
            if (current.compareTo(line.getUnitPrice()) != 0) {
                throw new SaleExceptions.StalePrice(line.getProductId(), line.getUnitPrice(), current);
            }
        }
    }

    void validatePaymentTotal(BigDecimal grandTotal, List<SaleDto.PaymentAllocationRequest> payments) {
        payments.forEach(payment -> {
            String status = normalize(payment.status());
            try {
                PaymentAllocationStatus.fromCode(status);
            } catch (IllegalArgumentException exception) {
                throw new SaleExceptions.Conflict("Only successful payment allocations can complete a POS sale");
            }
        });
        BigDecimal paid = payments.stream().map(SaleDto.PaymentAllocationRequest::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        if (paid.compareTo(grandTotal.setScale(2, RoundingMode.HALF_UP)) < 0) {
            throw new SaleExceptions.Conflict("Payment allocations must cover sale grand total");
        }
    }

    /**
     * Guards against silently accepting divergent client tax: when the client sends
     * per-line taxable/tax or tax snapshots, they must reconcile with the server-computed
     * authoritative totals or the request is rejected. Absent client tax is accepted since
     * the server is the source of truth.
     */
    void reconcileClientTotals(SaleDto.CreateSaleRequest request, BigDecimal serverTax,
                               List<SaleTax> serverTaxes) {
        BigDecimal clientLineTax = request.lines().stream()
                .map(SaleDto.CreateSaleLineRequest::taxAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        if (clientLineTax.signum() != 0
                && clientLineTax.compareTo(serverTax) != 0) {
            throw new SaleExceptions.Conflict(
                    "Client-supplied tax (" + clientLineTax + ") does not reconcile with server-computed tax ("
                            + serverTax + ")");
        }
        if (request.taxes() != null && !request.taxes().isEmpty()) {
            BigDecimal clientSnapshotTax = request.taxes().stream()
                    .map(SaleDto.TaxSnapshotRequest::taxAmount)
                    .filter(amount -> amount != null)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal serverSnapshotTax = serverTaxes.stream().map(SaleTax::taxAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
            if (clientSnapshotTax.signum() != 0 && clientSnapshotTax.compareTo(serverSnapshotTax) != 0) {
                throw new SaleExceptions.Conflict(
                        "Client-supplied tax snapshots (" + clientSnapshotTax
                                + ") do not reconcile with server-computed tax (" + serverSnapshotTax + ")");
            }
        }
    }

    private String normalize(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }
}
