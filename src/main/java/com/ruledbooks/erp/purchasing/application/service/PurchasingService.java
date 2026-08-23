package com.ruledbooks.erp.purchasing.application.service;

import com.ruledbooks.erp.purchasing.application.dto.PurchasingDto;
import com.ruledbooks.erp.purchasing.domain.model.PurchasingModels.Line;
import com.ruledbooks.erp.purchasing.domain.model.PurchasingModels.Order;
import com.ruledbooks.erp.purchasing.domain.repository.PurchasingRepository;
import com.ruledbooks.erp.purchasing.domain.repository.PurchasingWorkflowRepository;
import com.ruledbooks.erp.inventory.application.dto.InventoryDto;
import com.ruledbooks.erp.inventory.application.service.InventoryMovementService;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Year;

@Service
public class PurchasingService {
    private final PurchasingRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final PurchasingWorkflowRepository workflowRepository;
    private final InventoryMovementService inventoryMovementService;
    private final PayablePostingService payablePostingService;

    public PurchasingService(PurchasingRepository repository, AuditLogWriter auditLogWriter, PurchasingWorkflowRepository workflowRepository, InventoryMovementService inventoryMovementService, PayablePostingService payablePostingService) {
        this.repository = repository;
        this.auditLogWriter = auditLogWriter;
        this.workflowRepository = workflowRepository;
        this.inventoryMovementService = inventoryMovementService;
        this.payablePostingService = payablePostingService;
    }

    @Transactional
    public PurchasingDto.OrderResponse create(PurchasingDto.CreateOrderRequest request) {
        Long organizationId = organizationId();
        if (!repository.storeBelongsToOrganization(organizationId, request.storeId())) {
            throw new IllegalArgumentException("Store is outside the organization");
        }
        if (!repository.supplierBelongsToOrganization(organizationId, request.supplierId())) {
            throw new IllegalArgumentException("Supplier is outside the organization");
        }
        var lines = request.lines().stream()
                .map(line -> new Line(null, null, line.productId(), line.productUnitId(),
                        line.quantity().setScale(6), BigDecimal.ZERO.setScale(6), line.unitCost().setScale(6)))
                .toList();
        String orderNo = repository.nextOrderNumber(organizationId, request.storeId(), financialYear(request.orderDate()));
        Order saved = repository.create(new Order(null, organizationId, request.storeId(), request.supplierId(),
                request.warehouseId(), orderNo, "APPROVED", 0L, request.orderDate(), request.expectedDate(), lines));
        auditLogWriter.write(organizationId, CurrentUserContext.getCurrentUserId().orElse(null), "PURCHASE_ORDER",
                saved.id(), "CREATE", null, saved.toString());
        return map(saved);
    }

    @Transactional
    public Long receive(Long orderId, PurchasingDto.ReceiveRequest request) {
        Long org = organizationId(); Order order = workflowRepository.lockOrder(org, orderId).orElseThrow(() -> new IllegalArgumentException("Purchase order not found: " + orderId));
        for (var received : request.lines()) {
            var ordered = order.lines().stream().filter(x -> x.productId().equals(received.productId()) && x.productUnitId().equals(received.productUnitId())).findFirst().orElseThrow(() -> new IllegalArgumentException("Receipt line is not present on the purchase order: " + received.productId()));
            if (received.quantity().compareTo(ordered.orderedQty().subtract(ordered.receivedQty())) > 0) throw new IllegalArgumentException("Receipt quantity exceeds the outstanding purchase-order quantity for product " + received.productId());
        }
        Long receiptId = workflowRepository.createReceipt(org, order, request);
        auditLogWriter.write(org, CurrentUserContext.getCurrentUserId().orElse(null), "GOODS_RECEIPT", receiptId, "CREATE", null, request.toString());
        return receiptId;
    }

    @Transactional
    public Long invoice(Long orderId, Long receiptId, PurchasingDto.InvoiceRequest request) {
        Long org = organizationId(); Order order = repository.find(org, orderId).orElseThrow(() -> new IllegalArgumentException("Purchase order not found: " + orderId));
        if (workflowRepository.findReceipt(org, receiptId).isEmpty()) throw new IllegalArgumentException("Goods receipt not found: " + receiptId);
        BigDecimal subtotal = request.lines().stream().map(x -> x.quantity().multiply(x.unitCost())).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal tax = request.lines().stream().map(PurchasingDto.InvoiceLine::taxAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        Long invoiceId = workflowRepository.createInvoice(org, order, receiptId, request, subtotal, tax, subtotal.add(tax).setScale(2, java.math.RoundingMode.HALF_UP));
        BigDecimal cgst = request.lines().stream().map(x -> x.cgstAmount() == null ? BigDecimal.ZERO : x.cgstAmount()).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal sgst = request.lines().stream().map(x -> x.sgstAmount() == null ? BigDecimal.ZERO : x.sgstAmount()).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal igst = request.lines().stream().map(x -> x.igstAmount() == null ? BigDecimal.ZERO : x.igstAmount()).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal cess = request.lines().stream().map(x -> x.cessAmount() == null ? BigDecimal.ZERO : x.cessAmount()).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        payablePostingService.post(org, request.supplierId(), invoiceId, subtotal, cgst, sgst, igst, cess, subtotal.add(tax).setScale(2, java.math.RoundingMode.HALF_UP), request.invoiceDate());
        for (var line : request.lines()) {
            inventoryMovementService.post(new InventoryDto.CreateMovementRequest(order.warehouseId(), line.productId(), null, line.productUnitId(), "RECEIVED", line.quantity(), line.unitCost(), "PURCHASE_INVOICE", invoiceId, OffsetDateTime.now(), "purchase-invoice:" + invoiceId + ":product:" + line.productId()));
        }
        auditLogWriter.write(org, CurrentUserContext.getCurrentUserId().orElse(null), "PURCHASE_INVOICE", invoiceId, "CREATE", null, request.toString());
        return invoiceId;
    }

    @Transactional
    public Long returnGoods(PurchasingDto.ReturnRequest request) {
        Long org = organizationId();
        if (workflowRepository.findReceipt(org, request.goodsReceiptId()).isEmpty()) throw new IllegalArgumentException("Goods receipt not found: " + request.goodsReceiptId());
        Long storeId = workflowRepository.findReceiptStore(org, request.goodsReceiptId()).orElseThrow(() -> new IllegalArgumentException("Goods receipt store not found: " + request.goodsReceiptId()));
        Long returnId = workflowRepository.createReturn(org, storeId, request);
        auditLogWriter.write(org, CurrentUserContext.getCurrentUserId().orElse(null), "PURCHASE_RETURN", returnId, "CREATE", null, request.toString());
        return returnId;
    }

    @Transactional(readOnly = true)
    public PurchasingDto.OrderResponse get(Long id) {
        return repository.find(organizationId(), id)
                .map(this::map)
                .orElseThrow(() -> new IllegalArgumentException("Purchase order not found: " + id));
    }

    private PurchasingDto.OrderResponse map(Order order) {
        return new PurchasingDto.OrderResponse(order.id(), order.storeId(), order.supplierId(), order.warehouseId(),
                order.orderNo(), order.status(), order.version(), order.lines().stream()
                .map(line -> new PurchasingDto.OrderLineResponse(line.id(), line.productId(), line.productUnitId(),
                        line.orderedQty(), line.receivedQty(), line.unitCost())).toList());
    }
    private String financialYear(LocalDate date) { int year = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1; return year + "-" + String.valueOf(year + 1).substring(2); }
    private Long organizationId() { return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new); }
}
