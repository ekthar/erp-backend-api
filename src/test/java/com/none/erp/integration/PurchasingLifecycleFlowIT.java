package com.none.erp.integration;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.purchasing.application.dto.PurchasingDto;
import com.none.erp.purchasing.application.service.PurchasingService;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Full purchasing lifecycle against real PostgreSQL (Flyway V1..V546 applied by the
 * application context): purchase-order creation, approval, goods receipt, over-receipt
 * handling and purchase invoicing.
 *
 * <p>Regression coverage for PR issues #67-#72 and #74: every one of these endpoints used
 * to fail with {@code ClassCastException: java.sql.Date cannot be cast to java.time.LocalDate}
 * because the shared order mapping raw-cast the driver's {@code java.sql.Date}; receipt
 * creation (#74) failed through the same path via {@code lockOrder}. A passing run here
 * proves the {@code date} columns round-trip as {@link LocalDate} and that each lifecycle
 * step persists and reloads correctly.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PurchasingLifecycleFlowIT {

    @Autowired private PurchasingService purchasingService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long storeId;
    private Long warehouseId;
    private Long supplierId;
    private Long productId;
    private Long productUnitId;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @BeforeEach
    void seedMinimalTenant() {
        List<Long> orgs = jdbcTemplate.queryForList("SELECT id FROM organizations ORDER BY id LIMIT 1", Long.class);
        List<Long> users = jdbcTemplate.queryForList("SELECT id FROM users ORDER BY id LIMIT 1", Long.class);
        Assumptions.assumeTrue(!orgs.isEmpty() && !users.isEmpty(), "Seeded org and user required");
        Long organizationId = orgs.getFirst();
        Long userId = users.getFirst();
        storeId = jdbcTemplate.queryForObject(
                "SELECT id FROM stores WHERE organization_id = ? ORDER BY id LIMIT 1", Long.class, organizationId);
        Assumptions.assumeTrue(storeId != null, "Seeded store required");
        CurrentUserContext.set(userId, organizationId, List.of("ORG_ADMIN"));

        String suffix = UUID.randomUUID().toString().substring(0, 8);

        warehouseId = jdbcTemplate.queryForObject(
                "INSERT INTO warehouses (store_id, code, name, is_stock_warehouse, allow_negative_stock, is_active, created_by) " +
                        "VALUES (?, ?, ?, TRUE, FALSE, TRUE, ?) RETURNING id",
                Long.class, storeId, "WH-" + suffix, "Flow warehouse " + suffix, userId);

        // Purchasing validates the supplier through the parties table (party_type = SUPPLIER).
        Long partyId = jdbcTemplate.queryForObject(
                "INSERT INTO parties (organization_id, party_type, code, legal_name, display_name, is_active, created_by, updated_by) " +
                        "VALUES (?, 'SUPPLIER', ?, ?, ?, TRUE, ?, ?) RETURNING id",
                Long.class, organizationId, "SUP-" + suffix, "Flow supplier " + suffix, "Flow supplier " + suffix, userId, userId);
        jdbcTemplate.update("INSERT INTO suppliers (party_id, supplier_code) VALUES (?, ?)", partyId, "SUP-" + suffix);
        supplierId = partyId;

        Long unitId = jdbcTemplate.queryForObject(
                "INSERT INTO units (organization_id, code, name, decimal_scale, created_by) VALUES (?, ?, ?, 2, ?) RETURNING id",
                Long.class, organizationId, "U-" + suffix, "Piece " + suffix, userId);
        productId = jdbcTemplate.queryForObject(
                "INSERT INTO products (organization_id, sku, name, product_type, is_active, created_by) " +
                        "VALUES (?, ?, ?, 'SIMPLE', TRUE, ?) RETURNING id",
                Long.class, organizationId, "SKU-" + suffix, "Flow product " + suffix, userId);
        productUnitId = jdbcTemplate.queryForObject(
                "INSERT INTO product_units (product_id, unit_id, organization_id, conversion_factor, is_base, created_by) " +
                        "VALUES (?, ?, ?, 1, TRUE, ?) RETURNING id",
                Long.class, productId, unitId, organizationId, userId);

        // Ledger mapping for the purchase invoice posting: accounts in a simple flat group.
        Long groupId = jdbcTemplate.queryForObject(
                "SELECT id FROM account_groups WHERE organization_id = ? ORDER BY id LIMIT 1", Long.class, organizationId);
        Long inventoryAccount = insertAccount(organizationId, groupId, "INV-" + suffix, "Inventory " + suffix, "ASSET", userId);
        Long inputCgstAccount = insertAccount(organizationId, groupId, "ICG-" + suffix, "Input CGST " + suffix, "ASSET", userId);
        Long inputSgstAccount = insertAccount(organizationId, groupId, "ISG-" + suffix, "Input SGST " + suffix, "ASSET", userId);
        Long inputIgstAccount = insertAccount(organizationId, groupId, "IIG-" + suffix, "Input IGST " + suffix, "ASSET", userId);
        Long payableAccount = insertAccount(organizationId, groupId, "PAY-" + suffix, "Supplier payable " + suffix, "LIABILITY", userId);
        jdbcTemplate.update("INSERT INTO purchase_ledger_mappings (organization_id, inventory_account_id, input_cgst_account_id, " +
                        "input_sgst_account_id, input_igst_account_id, payable_account_id) VALUES (?, ?, ?, ?, ?, ?) " +
                        "ON CONFLICT (organization_id) DO UPDATE SET inventory_account_id = EXCLUDED.inventory_account_id, " +
                        "input_cgst_account_id = EXCLUDED.input_cgst_account_id, input_sgst_account_id = EXCLUDED.input_sgst_account_id, " +
                        "input_igst_account_id = EXCLUDED.input_igst_account_id, payable_account_id = EXCLUDED.payable_account_id",
                organizationId, inventoryAccount, inputCgstAccount, inputSgstAccount, inputIgstAccount, payableAccount);
    }

    private Long insertAccount(Long organizationId, Long groupId, String code, String name, String type, Long userId) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO accounts (organization_id, account_group_id, code, name, account_type, currency, is_active, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, 'INR', TRUE, ?) RETURNING id",
                Long.class, organizationId, groupId, code, name, type, userId);
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void fullPurchasingLifecyclePersistsDatesReceiptsAndInvoices() {
        // 1. Create (POST /purchase-orders) — used to die in the shared date mapping.
        var created = purchasingService.create(new PurchasingDto.CreateOrderRequest(
                storeId, supplierId, warehouseId, LocalDate.now(), LocalDate.now().plusDays(7),
                List.of(new PurchasingDto.OrderLine(productId, productUnitId,
                        new BigDecimal("10"), new BigDecimal("25.00")))));
        assertThat(created.status()).isEqualTo("DRAFT");
        assertThat(created.lines()).hasSize(1);
        assertThat(created.lines().getFirst().orderedQty()).isEqualByComparingTo(new BigDecimal("10"));

        LocalDate orderDate = jdbcTemplate.queryForObject(
                "SELECT order_date FROM purchase_orders WHERE id = ?", LocalDate.class, created.id());
        assertThat(orderDate).isEqualTo(LocalDate.now());

        // 2. Approve (POST /purchase-orders/{id}/approve) — re-reads the order through the
        //    same mapping.
        var approved = purchasingService.approve(created.id());
        assertThat(approved.status()).isEqualTo("APPROVED");

        // 3. Receive (POST /purchase-orders/{id}/receipts) — #74, same shared mapping via lockOrder.
        Long receiptId = purchasingService.receive(created.id(), new PurchasingDto.ReceiveRequest(
                warehouseId,
                List.of(new PurchasingDto.ReceiptLine(productId, productUnitId, null,
                        new BigDecimal("6"), new BigDecimal("25.00"), LocalDate.now().plusMonths(6)))));
        assertThat(receiptId).isNotNull();
        LocalDate expiryDate = jdbcTemplate.queryForObject(
                "SELECT expiry_date FROM goods_receipt_lines WHERE goods_receipt_id = ?", LocalDate.class, receiptId);
        assertThat(expiryDate).isEqualTo(LocalDate.now().plusMonths(6));
        BigDecimal receivedQty = jdbcTemplate.queryForObject(
                "SELECT received_qty FROM purchase_order_lines WHERE purchase_order_id = ?", BigDecimal.class, created.id());
        assertThat(receivedQty).isEqualByComparingTo(new BigDecimal("6"));

        // 4. Over-receipt: plain receive rejects it, the over-receipt variant with a reason accepts it.
        var overLine = new PurchasingDto.ReceiptLine(productId, productUnitId, null,
                new BigDecimal("50"), new BigDecimal("25.00"), null);
        assertThatThrownBy(() -> purchasingService.receive(created.id(),
                new PurchasingDto.ReceiveRequest(warehouseId, List.of(overLine))))
                .isInstanceOf(com.none.erp.purchasing.domain.exception.PurchasingExceptions.OverReceiptNotAuthorized.class);
        Long overReceiptId = purchasingService.receiveApprovedOverage(created.id(),
                new PurchasingDto.ReceiveRequest(warehouseId, List.of(overLine), true, "Supplier shipped extra stock",
                        BigDecimal.ZERO, "INVENTORY_COST"));
        assertThat(overReceiptId).isNotNull();

        // 5. Invoice (POST /purchase-orders/{id}/invoices/{receiptId}) — zero-tax lines so the
        //    payable reconciliation holds.
        Long goodsReceiptLineId = jdbcTemplate.queryForObject(
                "SELECT id FROM goods_receipt_lines WHERE goods_receipt_id = ?", Long.class, receiptId);
        Long invoiceId = purchasingService.invoice(created.id(), receiptId, new PurchasingDto.InvoiceRequest(
                supplierId, "INV-FLOW-" + UUID.randomUUID().toString().substring(0, 8), LocalDate.now(),
                List.of(new PurchasingDto.InvoiceLine(productId, productUnitId, new BigDecimal("6"),
                        new BigDecimal("25.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, goodsReceiptLineId))));
        assertThat(invoiceId).isNotNull();
        LocalDate invoiceDate = jdbcTemplate.queryForObject(
                "SELECT invoice_date FROM purchase_invoices WHERE id = ?", LocalDate.class, invoiceId);
        assertThat(invoiceDate).isEqualTo(LocalDate.now());

        // The purchase invoice posting produced a balanced journal entry.
        var posting = jdbcTemplate.queryForMap(
                "SELECT COALESCE(sum(l.debit), 0) AS debits, COALESCE(sum(l.credit), 0) AS credits " +
                        "FROM journal_entries e JOIN journal_entry_lines l ON l.journal_entry_id = e.id " +
                        "WHERE e.source_type = 'PURCHASE_INVOICE' AND e.source_id = ?", invoiceId);
        assertThat(((BigDecimal) posting.get("debits"))).isEqualByComparingTo(new BigDecimal("150.00"));
        assertThat(((BigDecimal) posting.get("credits"))).isEqualByComparingTo(new BigDecimal("150.00"));

        // 6. GET /purchase-orders/{id} keeps mapping dates correctly after the whole lifecycle.
        var reloaded = purchasingService.get(created.id());
        assertThat(reloaded.status()).isEqualTo("APPROVED");
    }
}
