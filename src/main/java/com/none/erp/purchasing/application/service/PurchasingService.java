package com.none.erp.purchasing.application.service;

import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.inventory.domain.model.MovementType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.purchasing.application.dto.PurchasingDto;
import com.none.erp.purchasing.domain.exception.PurchasingExceptions;
import com.none.erp.purchasing.domain.model.PurchaseOrder;
import com.none.erp.purchasing.domain.model.PurchaseOrderLine;
import com.none.erp.purchasing.domain.model.PurchaseOrderStatus;
import com.none.erp.shared.domain.status.StatusTransitions;
import com.none.erp.purchasing.domain.repository.PurchasingRepository;
import com.none.erp.purchasing.domain.repository.PurchasingReadRepository;
import com.none.erp.purchasing.domain.repository.PurchasingWorkflowRepository;
import com.none.erp.accounting.contract.AccountingPostingContract;
import com.none.erp.purchasing.event.PurchaseReceivedEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.party.contract.PartyContract;
import com.none.erp.product.contract.ProductContract;
import com.none.erp.store.contract.StoreContract;
import com.none.erp.warehouse.contract.WarehouseContract;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.util.FinancialYearUtil;

@Service
public class PurchasingService {

    private final PurchasingRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final PurchasingWorkflowRepository workflowRepository;
    private final PurchasingReadRepository readRepository;
    private final InventoryMovementService inventoryMovementService;
    private final AccountingPostingContract accountingPostingContract;
    private final StoreContract storeContract;
    private final WarehouseContract warehouseContract;
    private final PartyContract partyContract;
    private final ProductContract productContract;
    private final OutboxEventAppender outboxEventAppender;
    private final ObjectMapper objectMapper;

    public PurchasingService(
            PurchasingRepository repository,
            AuditLogWriter auditLogWriter,
            PurchasingWorkflowRepository workflowRepository,
            PurchasingReadRepository readRepository,
            InventoryMovementService inventoryMovementService,
            AccountingPostingContract accountingPostingContract,
            StoreContract storeContract,
            WarehouseContract warehouseContract,
            PartyContract partyContract,
            ProductContract productContract,
            OutboxEventAppender outboxEventAppender,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.auditLogWriter = auditLogWriter;
        this.workflowRepository = workflowRepository;
        this.readRepository = readRepository;
        this.inventoryMovementService = inventoryMovementService;
        this.accountingPostingContract = accountingPostingContract;
        this.storeContract = storeContract;
        this.warehouseContract = warehouseContract;
        this.partyContract = partyContract;
        this.productContract = productContract;
        this.outboxEventAppender = outboxEventAppender;
        this.objectMapper = objectMapper;
    }

    private String auditSnapshot(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize purchasing audit snapshot", e);
        }
    }


    @Transactional(readOnly = true)
    public PageResponse<PurchasingDto.ReceiptResponse> listReceipts(int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = organizationId();
        List<PurchasingDto.ReceiptResponse> content = readRepository
                .listReceipts(organizationId, size, page * size)
                .stream()
                .map(row -> new PurchasingDto.ReceiptResponse(
                        row.id(), row.storeId(), row.warehouseId(), row.supplierId(),
                        row.purchaseOrderId(), row.receiptNo(), row.status(),
                        row.landedCostTotal(), row.receivedAt(), row.lineCount()))
                .toList();
        long total = readRepository.countReceipts(organizationId);
        return PageResponse.of(content, page, size, total);
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchasingDto.InvoiceResponse> listInvoices(Long supplierId, int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = organizationId();
        List<PurchasingDto.InvoiceResponse> content = readRepository
                .listInvoices(organizationId, supplierId, size, page * size)
                .stream()
                .map(row -> new PurchasingDto.InvoiceResponse(
                        row.id(), row.storeId(), row.supplierId(), row.invoiceNo(),
                        row.invoiceDate(), row.dueDate(), row.subtotal(), row.taxAmount(),
                        row.grandTotal(), row.status(), row.lineCount()))
                .toList();
        long total = readRepository.countInvoices(organizationId, supplierId);
        return PageResponse.of(content, page, size, total);
    }

    @Transactional(readOnly = true)
    public PurchasingDto.PayableBalanceResponse supplierPayables(Long supplierId) {
        Long organizationId = organizationId();
        List<PurchasingDto.PayableDocument> documents =
                readRepository.findPayableDocuments(organizationId, supplierId);
        BigDecimal balance = documents.stream()
                .map(PurchasingDto.PayableDocument::balance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PurchasingDto.PayableBalanceResponse(supplierId, balance, documents);
    }


    @Transactional
    public PurchasingDto.OrderResponse create(PurchasingDto.CreateOrderRequest request) {
        Long organizationId = organizationId();
        validateOrderReferences(organizationId, request);

        var lines = request.lines().stream()
                .map(line -> new PurchaseOrderLine(
                        null,
                        null,
                        line.productId(),
                        line.productUnitId(),
                        line.quantity().setScale(6, RoundingMode.HALF_UP),
                        BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP),
                        line.unitCost().setScale(6, RoundingMode.HALF_UP)))
                .toList();

        String orderNumber = repository.nextOrderNumber(
                organizationId,
                request.storeId(),
                FinancialYearUtil.financialYear(request.orderDate()));
        PurchaseOrder saved = repository.create(new PurchaseOrder(
                null,
                organizationId,
                request.storeId(),
                request.supplierId(),
                request.warehouseId(),
                orderNumber,
                PurchaseOrderStatus.DRAFT.code(),
                0L,
                request.orderDate(),
                request.expectedDate(),
                lines));

        auditLogWriter.write(
                organizationId,
                CurrentUserContext.getCurrentUserId().orElse(null),
                "PURCHASE_ORDER",
                saved.id(),
                ActionType.CREATE.name(),
                null,
                auditSnapshot(saved));
        return map(saved);
    }

    @Transactional
    public PurchasingDto.OrderResponse approve(Long orderId) {
        Long organizationId = organizationId();
        PurchaseOrder current = repository.find(organizationId, orderId)
                .orElseThrow(() -> new PurchasingExceptions.OrderNotFound(orderId));
        StatusTransitions.require(PurchaseOrderStatus.fromCode(current.status()), PurchaseOrderStatus.APPROVED,
                () -> new PurchasingExceptions.InvalidOrderState("Only draft purchase orders can be approved"));
        if (!repository.approve(organizationId, orderId)) {
            throw new PurchasingExceptions.VersionConflict(orderId);
        }

        PurchaseOrder approved = repository.find(organizationId, orderId)
                .orElseThrow(() -> new IllegalStateException("Approved purchase order could not be reloaded"));
        auditLogWriter.write(
                organizationId,
                CurrentUserContext.getCurrentUserId().orElse(null),
                "PURCHASE_ORDER",
                orderId,
                ActionType.APPROVE.name(),
                auditSnapshot(current),
                auditSnapshot(approved));
        return map(approved);
    }

    @Transactional
    public Long receive(Long orderId, PurchasingDto.ReceiveRequest request) {
        return receive(orderId, request, false);
    }

    @Transactional
    public Long receiveApprovedOverage(Long orderId, PurchasingDto.ReceiveRequest request) {
        return receive(orderId, request, true);
    }

    private Long receive(Long orderId, PurchasingDto.ReceiveRequest request, boolean authorizedOverage) {
        Long organizationId = organizationId();
        Long actorId = CurrentUserContext.getCurrentUserId().orElse(null);
        PurchaseOrder order = workflowRepository.lockOrder(organizationId, orderId)
                .orElseThrow(() -> new PurchasingExceptions.OrderNotFound(orderId));
        requireApproved(order);
        if (!warehouseContract.belongsToStore(organizationId, order.storeId(), request.warehouseId())) {
            throw new IllegalArgumentException("Warehouse is outside the selected store or organization");
        }

        ensureUniqueReceiptLines(request);
        boolean overage = false;
        for (var received : request.lines()) {
            var ordered = order.lines().stream()
                    .filter(line -> line.productId().equals(received.productId())
                            && line.productUnitId().equals(received.productUnitId()))
                    .findFirst()
                    .orElseThrow(() -> new PurchasingExceptions.ValidationFailed(
                            "Receipt line is not present on the purchase order: " + received.productId()));
            if (received.quantity().compareTo(ordered.orderedQty().subtract(ordered.receivedQty())) > 0) {
                overage = true;
            }
        }
        if (overage && !authorizedOverage) {
            throw new PurchasingExceptions.OverReceiptNotAuthorized();
        }
        if (overage && (request.overReceiptReason() == null || request.overReceiptReason().isBlank())) {
            throw new PurchasingExceptions.ValidationFailed("An over-receipt reason is required");
        }

        Long receiptId = workflowRepository.createReceipt(
                organizationId,
                order,
                request,
                overage,
                actorId,
                request.overReceiptReason());
        auditLogWriter.write(
                organizationId,
                actorId,
                "GOODS_RECEIPT",
                receiptId,
                ActionType.CREATE.name(),
                null,
                auditSnapshot(request));

        List<PurchaseReceivedEvent.Line> eventLines = request.lines().stream()
                .map(line -> new PurchaseReceivedEvent.Line(
                        line.productId(), line.productUnitId(), line.batchId(), line.quantity(), line.unitCost()))
                .toList();
        outboxEventAppender.append(new PurchaseReceivedEvent(
                organizationId, receiptId, order.id(), order.storeId(), order.supplierId(),
                order.warehouseId(), overage, eventLines, OffsetDateTime.now()));
        return receiptId;
    }

    @Transactional
    public Long invoice(Long orderId, Long receiptId, PurchasingDto.InvoiceRequest request) {
        Long organizationId = organizationId();
        PurchaseOrder order = workflowRepository.lockOrder(organizationId, orderId)
                .orElseThrow(() -> new PurchasingExceptions.OrderNotFound(orderId));
        requireApproved(order);
        if (!order.supplierId().equals(request.supplierId())) {
            throw new PurchasingExceptions.ValidationFailed("Invoice supplier does not match the purchase order supplier");
        }
        if (request.lines().stream().anyMatch(line -> line.goodsReceiptLineId() == null)) {
            throw new PurchasingExceptions.ValidationFailed("Every purchase invoice line must reference a goods-receipt line");
        }
        ensureUniqueInvoiceLines(request);
        if (workflowRepository.invoiceNumberExists(organizationId, request.supplierId(), request.invoiceNo().trim())) {
            throw new PurchasingExceptions.InvoiceNumberExists(request.invoiceNo().trim());
        }
        if (!workflowRepository.receiptBelongsToOrder(
                organizationId,
                receiptId,
                orderId,
                request.supplierId())) {
            throw new PurchasingExceptions.ValidationFailed("Goods receipt does not belong to this purchase order and supplier");
        }
        if (!workflowRepository.receiptCoversInvoiceLines(organizationId, receiptId, request)) {
            throw new PurchasingExceptions.ValidationFailed("Purchase invoice lines do not match the actual goods receipt quantities or costs");
        }

        BigDecimal subtotal = request.lines().stream()
                .map(line -> line.quantity().multiply(line.unitCost()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal tax = request.lines().stream()
                .map(PurchasingDto.InvoiceLine::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(tax).setScale(2, java.math.RoundingMode.HALF_UP);

        Long invoiceId = workflowRepository.createInvoice(
                organizationId,
                order,
                receiptId,
                request,
                subtotal,
                tax,
                total);
        BigDecimal cgst = request.lines().stream().map(line -> amount(line.cgstAmount())).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal sgst = request.lines().stream().map(line -> amount(line.sgstAmount())).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal igst = request.lines().stream().map(line -> amount(line.igstAmount())).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal cess = request.lines().stream().map(line -> amount(line.cessAmount())).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        accountingPostingContract.postPurchaseInvoice(new AccountingPostingContract.PurchaseInvoicePosting(
                organizationId,
                order.storeId(),
                request.supplierId(),
                invoiceId,
                subtotal,
                cgst,
                sgst,
                igst,
                cess,
                total,
                request.invoiceDate()));

        for (var line : request.lines()) {
            BigDecimal inventoryUnitCost = workflowRepository
                    .findReceiptInventoryUnitCost(organizationId, receiptId, line.goodsReceiptLineId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Receipt inventory cost was not found for line " + line.goodsReceiptLineId()));
            inventoryMovementService.post(new InventoryDto.CreateMovementRequest(
                    order.warehouseId(),
                    line.productId(),
                    null,
                    line.productUnitId(),
                    MovementType.RECEIVED.name(),
                    line.quantity(),
                    inventoryUnitCost,
                    "PURCHASE_INVOICE",
                    invoiceId,
                    OffsetDateTime.now(),
                    "purchase-invoice:" + invoiceId + ":product:" + line.productId()));
        }
        auditLogWriter.write(
                organizationId,
                CurrentUserContext.getCurrentUserId().orElse(null),
                "PURCHASE_INVOICE",
                invoiceId,
                ActionType.CREATE.name(),
                null,
                auditSnapshot(request));
        return invoiceId;
    }

    @Transactional
    public Long returnGoods(PurchasingDto.ReturnRequest request) {
        Long organizationId = organizationId();
        ensureUniqueReturnLines(request);
        // Serialize concurrent returns of the same receipt: the coverage check below is
        // check-then-act against purchase_return_lines, so the receipt and its lines must
        // be locked FOR UPDATE first (same mechanism as receive()/invoice() lockOrder).
        if (!workflowRepository.lockReceipt(organizationId, request.goodsReceiptId())) {
            throw new PurchasingExceptions.ReceiptNotFound(request.goodsReceiptId());
        }
        if (!workflowRepository.receiptCoversReturnLines(organizationId, request.goodsReceiptId(), request)) {
            throw new PurchasingExceptions.ValidationFailed("Purchase return lines do not match the recorded goods receipt");
        }
        Long storeId = workflowRepository.findReceiptStore(organizationId, request.goodsReceiptId())
                .orElseThrow(() -> new IllegalArgumentException("Goods receipt store not found: " + request.goodsReceiptId()));
        Long warehouseId = workflowRepository.findReceiptWarehouse(organizationId, request.goodsReceiptId())
                .orElseThrow(() -> new IllegalArgumentException("Goods receipt warehouse not found: " + request.goodsReceiptId()));
        Long returnId = workflowRepository.createReturn(organizationId, storeId, request);
        var returnAmounts = workflowRepository.findReturnAmounts(organizationId, returnId)
                .orElseThrow(() -> new IllegalStateException("Purchase return totals were not created"));
        accountingPostingContract.postPurchaseReturnReversal(new AccountingPostingContract.PurchaseReturnPosting(
                organizationId,
                storeId,
                request.supplierId(),
                returnId,
                returnAmounts.subtotal(),
                returnAmounts.cgst(),
                returnAmounts.sgst(),
                returnAmounts.igst(),
                returnAmounts.cess(),
                returnAmounts.total(),
                LocalDate.now()));
        for (var line : request.lines()) {
            // Inventory left the warehouse at landed cost (unit_cost + landed_cost/qty),
            // so the return OUT must be valued on the same basis, not the raw line cost.
            BigDecimal inventoryUnitCost = workflowRepository
                    .findReceiptInventoryUnitCost(organizationId, request.goodsReceiptId(), line.goodsReceiptLineId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Receipt inventory cost was not found for line " + line.goodsReceiptLineId()));
            inventoryMovementService.post(new InventoryDto.CreateMovementRequest(
                    warehouseId,
                    line.productId(),
                    line.productBatchId(),
                    line.productUnitId(),
                    "OUT",
                    line.quantity().negate(),
                    inventoryUnitCost,
                    "PURCHASE_RETURN",
                    returnId,
                    OffsetDateTime.now(),
                    "purchase-return:" + returnId + ":receipt-line:" + line.goodsReceiptLineId()));
        }
        auditLogWriter.write(
                organizationId,
                CurrentUserContext.getCurrentUserId().orElse(null),
                "PURCHASE_RETURN",
                returnId,
                ActionType.CREATE.name(),
                null,
                auditSnapshot(request));
        return returnId;
    }

    @Transactional(readOnly = true)
    public PurchasingDto.OrderResponse get(Long id) {
        return repository.find(organizationId(), id)
                .map(this::map)
                .orElseThrow(() -> new PurchasingExceptions.OrderNotFound(id));
    }

    private void ensureUniqueReceiptLines(PurchasingDto.ReceiveRequest request) {
        long distinctLines = request.lines().stream()
                .map(line -> line.productId() + ":" + line.productUnitId())
                .distinct()
                .count();
        if (distinctLines != request.lines().size()) {
            throw new PurchasingExceptions.DuplicateLines("Receipt cannot contain duplicate product and unit lines");
        }
    }

    private void ensureUniqueInvoiceLines(PurchasingDto.InvoiceRequest request) {
        long distinctLines = request.lines().stream()
                .map(PurchasingDto.InvoiceLine::goodsReceiptLineId)
                .distinct()
                .count();
        if (distinctLines != request.lines().size()) {
            throw new PurchasingExceptions.DuplicateLines("Purchase invoice cannot contain duplicate goods-receipt lines");
        }
    }

    private void ensureUniqueReturnLines(PurchasingDto.ReturnRequest request) {
        long distinctLines = request.lines().stream()
                .map(PurchasingDto.ReturnLine::goodsReceiptLineId)
                .distinct()
                .count();
        if (distinctLines != request.lines().size()) {
            throw new PurchasingExceptions.DuplicateLines("Purchase return cannot contain duplicate goods-receipt lines");
        }
    }

    private void validateOrderReferences(Long organizationId, PurchasingDto.CreateOrderRequest request) {
        if (!storeContract.existsByIdAndOrganizationId(request.storeId(), organizationId)) {
            throw new PurchasingExceptions.ReferenceViolation("Store is outside the organization");
        }
        if (!partyContract.isSupplierInOrganization(organizationId, request.supplierId())) {
            throw new PurchasingExceptions.ReferenceViolation("Supplier is outside the organization");
        }
        if (!warehouseContract.belongsToStore(organizationId, request.storeId(), request.warehouseId())) {
            throw new PurchasingExceptions.ReferenceViolation("Warehouse is outside the selected store or organization");
        }
        for (var line : request.lines()) {
            if (!productContract.existsInOrganization(organizationId, line.productId())) {
                throw new PurchasingExceptions.ReferenceViolation("Product is outside the organization: " + line.productId());
            }
            if (!productContract.productUnitBelongsToProduct(organizationId, line.productId(), line.productUnitId())) {
                throw new PurchasingExceptions.ReferenceViolation("Product unit does not belong to the product and organization: " + line.productUnitId());
            }
        }
    }

    private void requireApproved(PurchaseOrder order) {
        if (PurchaseOrderStatus.fromCode(order.status()) != PurchaseOrderStatus.APPROVED) {
            throw new PurchasingExceptions.InvalidOrderState("Purchase order must be approved before this operation");
        }
    }

    private BigDecimal amount(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private PurchasingDto.OrderResponse map(PurchaseOrder order) {
        return new PurchasingDto.OrderResponse(
                order.id(),
                order.storeId(),
                order.supplierId(),
                order.warehouseId(),
                order.orderNo(),
                order.status(),
                order.version(),
                order.lines().stream()
                        .map(line -> new PurchasingDto.OrderLineResponse(
                                line.id(),
                                line.productId(),
                                line.productUnitId(),
                                line.orderedQty(),
                                line.receivedQty(),
                                line.unitCost()))
                        .toList());
    }


    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }
}
