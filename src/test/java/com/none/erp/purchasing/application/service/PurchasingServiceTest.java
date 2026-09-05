package com.none.erp.purchasing.application.service;

import com.none.erp.inventory.application.service.InventoryMovementService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.purchasing.application.dto.PurchasingDto;
import com.none.erp.purchasing.domain.exception.PurchasingExceptions;
import com.none.erp.purchasing.domain.model.PurchaseOrder;
import com.none.erp.purchasing.domain.model.PurchaseOrderLine;
import com.none.erp.purchasing.domain.repository.PurchasingRepository;
import com.none.erp.purchasing.domain.repository.PurchasingReadRepository;
import com.none.erp.purchasing.domain.repository.PurchasingWorkflowRepository;
import com.none.erp.accounting.contract.AccountingPostingContract;
import com.none.erp.party.contract.PartyContract;
import com.none.erp.product.contract.ProductContract;
import com.none.erp.store.contract.StoreContract;
import com.none.erp.warehouse.contract.WarehouseContract;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchasingServiceTest {

    @Mock
    private PurchasingRepository repository;

    @Mock
    private PurchasingWorkflowRepository workflow;

    @Mock
    private PurchasingReadRepository readRepository;

    @Mock
    private InventoryMovementService inventory;

    @Mock
    private AuditLogWriter audit;

    @Mock
    private AccountingPostingContract payable;

    @Mock
    private StoreContract storeContract;

    @Mock
    private WarehouseContract warehouseContract;

    @Mock
    private PartyContract partyContract;

    @Mock
    private ProductContract productContract;

    @Mock
    private com.none.erp.outbox.application.OutboxEventAppender outboxEventAppender;

    private PurchasingService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new PurchasingService(repository, audit, workflow, readRepository, inventory, payable,
                storeContract, warehouseContract, partyContract, productContract, outboxEventAppender,
                new ObjectMapper()
                        .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                        .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void listsReceiptsScopedToTheCurrentOrganization() {
        when(readRepository.listReceipts(42L, 20, 0))
                .thenReturn(List.of(new PurchasingDto.ReceiptRow(
                        1L, 5L, 7L, 9L, 8L, "GR-1", "RECEIVED",
                        new BigDecimal("0.00"),
                        LocalDate.of(2026, 8, 20).atStartOfDay().atOffset(java.time.ZoneOffset.UTC),
                        2L)));
        when(readRepository.countReceipts(42L)).thenReturn(1L);

        var page = service.listReceipts(0, 20);

        assertThat(page.totalElements()).isEqualTo(1L);
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).receiptNo()).isEqualTo("GR-1");
        assertThat(page.content().get(0).lineCount()).isEqualTo(2L);
    }

    @Test
    void listsInvoicesFilteredBySupplier() {
        when(readRepository.listInvoices(42L, 9L, 20, 0))
                .thenReturn(List.of(new PurchasingDto.InvoiceRow(
                        1L, 5L, 9L, "INV-1", LocalDate.of(2026, 8, 1), null,
                        new BigDecimal("500.00"), new BigDecimal("90.00"),
                        new BigDecimal("590.00"), "UNPAID", 1L)));
        when(readRepository.countInvoices(42L, 9L)).thenReturn(1L);

        var page = service.listInvoices(9L, 0, 20);

        assertThat(page.totalElements()).isEqualTo(1L);
        assertThat(page.content().get(0).grandTotal()).isEqualByComparingTo("590.00");
    }

    @Test
    void sumsSupplierPayableDocumentBalances() {
        when(readRepository.findPayableDocuments(42L, 9L)).thenReturn(List.of(
                new PurchasingDto.PayableDocument(1L, "PURCHASE_INVOICE", 2L,
                        new BigDecimal("500.00"), BigDecimal.ZERO, new BigDecimal("500.00"),
                        LocalDate.of(2026, 9, 1)),
                new PurchasingDto.PayableDocument(2L, "SUPPLIER_PAYMENT", 3L,
                        BigDecimal.ZERO, new BigDecimal("200.00"), new BigDecimal("-200.00"),
                        null)));

        var balance = service.supplierPayables(9L);

        assertThat(balance.supplierId()).isEqualTo(9L);
        assertThat(balance.balance()).isEqualByComparingTo("300.00");
        assertThat(balance.documents()).hasSize(2);
    }

    @Test
    void rejectsInvalidPageSizeForReceiptListing() {
        assertThatThrownBy(() -> service.listReceipts(0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsCrossTenantStore() {
        when(storeContract.existsByIdAndOrganizationId(1L, 42L)).thenReturn(false);

        assertThatThrownBy(() -> service.create(createRequest()))
                .isInstanceOf(PurchasingExceptions.ReferenceViolation.class)
                .hasMessageContaining("Store");
        verifyNoInteractions(workflow, payable);
    }

    @Test
    void createsPurchaseOrderAsDraft() {
        stubValidReferences();
        when(repository.nextOrderNumber(eq(42L), eq(1L), anyString())).thenReturn("PO-2026-000001");
        when(repository.create(any(PurchaseOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PurchasingDto.OrderResponse response = service.create(createRequest());

        assertThat(response.status()).isEqualTo("DRAFT");
        ArgumentCaptor<PurchaseOrder> orderCaptor = ArgumentCaptor.forClass(PurchaseOrder.class);
        verify(repository).create(orderCaptor.capture());
        assertThat(orderCaptor.getValue().status()).isEqualTo("DRAFT");
    }

    @Test
    void allocatesFinancialYearNumberBeforeCreatingOrder() {
        stubValidReferences();
        when(repository.nextOrderNumber(eq(42L), eq(1L), anyString())).thenReturn("PO-2026-000001");
        when(repository.create(any(PurchaseOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(new PurchasingDto.CreateOrderRequest(
                1L,
                2L,
                3L,
                LocalDate.of(2026, 4, 1),
                null,
                List.of(new PurchasingDto.OrderLine(4L, 5L, BigDecimal.ONE, BigDecimal.TEN))));

        verify(repository).nextOrderNumber(42L, 1L, "2026-27");
    }

    @Test
    void approvesDraftExactlyOnceAndAuditsTheTransition() {
        PurchaseOrder draft = order("DRAFT", 0L);
        PurchaseOrder approved = order("APPROVED", 1L);
        when(repository.find(42L, 10L)).thenReturn(Optional.of(draft), Optional.of(approved));
        when(repository.approve(42L, 10L)).thenReturn(true);

        PurchasingDto.OrderResponse response = service.approve(10L);

        assertThat(response.status()).isEqualTo("APPROVED");
        verify(repository).approve(42L, 10L);
        verify(audit).write(eq(42L), eq(7L), eq("PURCHASE_ORDER"), eq(10L), eq("APPROVE"), anyString(), anyString());
    }

    @Test
    void doesNotReapproveAnAlreadyApprovedOrder() {
        when(repository.find(42L, 10L)).thenReturn(Optional.of(order("APPROVED", 1L)));

        assertThatThrownBy(() -> service.approve(10L))
                .isInstanceOf(PurchasingExceptions.InvalidOrderState.class)
                .hasMessageContaining("Only draft");
    }

    @Test
    void rejectsDuplicateReceiptProductLines() {
        when(workflow.lockOrder(42L, 10L)).thenReturn(Optional.of(order("APPROVED", 1L)));
        // Warehouse binding is validated before line-level validation.
        when(warehouseContract.belongsToStore(42L, 1L, 3L)).thenReturn(true);
        PurchasingDto.ReceiveRequest request = new PurchasingDto.ReceiveRequest(
                3L,
                List.of(
                        new PurchasingDto.ReceiptLine(4L, 5L, null, BigDecimal.ONE, BigDecimal.TEN, null),
                        new PurchasingDto.ReceiptLine(4L, 5L, null, BigDecimal.ONE, BigDecimal.TEN, null)));

        assertThatThrownBy(() -> service.receive(10L, request))
                .isInstanceOf(PurchasingExceptions.DuplicateLines.class)
                .hasMessageContaining("duplicate product and unit");
        verifyNoInteractions(inventory, payable);
    }

    @Test
    void rejectsDuplicateGoodsReceiptLinesOnAnInvoice() {
        when(workflow.lockOrder(42L, 10L)).thenReturn(Optional.of(order("APPROVED", 1L)));
        PurchasingDto.InvoiceLine line = new PurchasingDto.InvoiceLine(
                4L,
                5L,
                BigDecimal.ONE,
                BigDecimal.TEN,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                20L);
        PurchasingDto.InvoiceRequest request = new PurchasingDto.InvoiceRequest(
                2L,
                "INV-1",
                LocalDate.of(2026, 4, 2),
                List.of(line, line));

        assertThatThrownBy(() -> service.invoice(10L, 30L, request))
                .isInstanceOf(PurchasingExceptions.DuplicateLines.class)
                .hasMessageContaining("duplicate goods-receipt lines");
        verifyNoInteractions(inventory, payable);
    }

    @Test
    void rejectsDuplicateGoodsReceiptLinesOnAReturn() {
        PurchasingDto.ReturnLine line = new PurchasingDto.ReturnLine(
                20L, 4L, 5L, null, BigDecimal.ONE, BigDecimal.TEN);
        PurchasingDto.ReturnRequest request = new PurchasingDto.ReturnRequest(
                30L, 2L, List.of(line, line));

        assertThatThrownBy(() -> service.returnGoods(request))
                .isInstanceOf(PurchasingExceptions.DuplicateLines.class)
                .hasMessageContaining("duplicate goods-receipt lines");
        verifyNoInteractions(inventory, payable);
    }

    @Test
    void refusesGoodsReceiptUntilPurchaseOrderIsApproved() {
        when(workflow.lockOrder(42L, 10L)).thenReturn(Optional.of(order("DRAFT", 0L)));
        PurchasingDto.ReceiveRequest request = new PurchasingDto.ReceiveRequest(
                3L,
                List.of(new PurchasingDto.ReceiptLine(4L, 5L, null, BigDecimal.ONE, BigDecimal.TEN, null)));

        assertThatThrownBy(() -> service.receive(10L, request))
                .isInstanceOf(PurchasingExceptions.InvalidOrderState.class)
                .hasMessageContaining("must be approved");
        verifyNoInteractions(inventory, payable);
    }

    private void stubValidReferences() {
        when(storeContract.existsByIdAndOrganizationId(1L, 42L)).thenReturn(true);
        when(partyContract.isSupplierInOrganization(42L, 2L)).thenReturn(true);
        when(warehouseContract.belongsToStore(42L, 1L, 3L)).thenReturn(true);
        when(productContract.existsInOrganization(42L, 4L)).thenReturn(true);
        when(productContract.productUnitBelongsToProduct(42L, 4L, 5L)).thenReturn(true);
    }

    private PurchasingDto.CreateOrderRequest createRequest() {
        return new PurchasingDto.CreateOrderRequest(
                1L,
                2L,
                3L,
                LocalDate.of(2026, 4, 1),
                null,
                List.of(new PurchasingDto.OrderLine(4L, 5L, BigDecimal.ONE, BigDecimal.TEN)));
    }

    private PurchaseOrder order(String status, long version) {
        return new PurchaseOrder(
                10L,
                42L,
                1L,
                2L,
                3L,
                "PO-2026-000001",
                status,
                version,
                LocalDate.of(2026, 4, 1),
                null,
                List.of(new PurchaseOrderLine(20L, 10L, 4L, 5L, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.TEN)));
    }
}
