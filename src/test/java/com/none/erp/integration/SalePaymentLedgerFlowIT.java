package com.none.erp.integration;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.application.service.SaleService;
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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Composed sale-to-ledger flow against real PostgreSQL (Flyway V1..V536 applied by the application
 * context). A minimal tenant is seeded with SQL (store/warehouse/product/unit/price list/register/
 * session/cash payment method/inventory balance/ledger mapping), then a sale is created, completed
 * and paid in cash through the real service layer. The test pins the three cross-module guarantees
 * of a completed sale:
 * <ol>
 *   <li>the inventory balance was decremented by the sold quantity (reserve + consume);</li>
 *   <li>the accounting module posted a balanced journal entry for the sale (sum(debit) = sum(credit));</li>
 *   <li>the outbox event fanned out for downstream consumers.</li>
 * </ol>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SalePaymentLedgerFlowIT {

    @Autowired private SaleService saleService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long storeId;
    private Long warehouseId;
    private Long productId;
    private Long productUnitId;
    private Long registerId;
    private Long registerSessionId;
    private Long cashPaymentMethodId;
    private BigDecimal balanceBefore;
    private final BigDecimal unitPrice = new BigDecimal("50.00");
    private final BigDecimal quantity = new BigDecimal("2");

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @BeforeEach
    void seedMinimalTenant() {
        // Org 1, its users and the default store are provided by V3/V4 seed migrations.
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
        Long cashAccountId = jdbcTemplate.queryForObject(
                "SELECT id FROM accounts WHERE organization_id = ? AND code = '1010'", Long.class, organizationId);
        Long revenueAccountId = jdbcTemplate.queryForObject(
                "SELECT id FROM accounts WHERE organization_id = ? AND code = '4010'", Long.class, organizationId);
        Long receivableAccountId = jdbcTemplate.queryForObject(
                "SELECT id FROM accounts WHERE organization_id = ? AND code = '1030'", Long.class, organizationId);
        Long outputCgstAccountId = jdbcTemplate.queryForObject(
                "SELECT id FROM accounts WHERE organization_id = ? AND code = '2100'", Long.class, organizationId);

        warehouseId = insert("INSERT INTO warehouses (store_id, code, name, is_stock_warehouse, " +
                "allow_negative_stock, is_active, created_by) VALUES (?, ?, ?, TRUE, FALSE, TRUE, ?)",
                storeId, "WH-" + suffix, "Flow warehouse " + suffix, userId);

        // The sale tax context resolver requires an active GST registration for the selling store.
        jdbcTemplate.update("INSERT INTO gst_registrations (organization_id, store_id, gstin, state_code, legal_name, created_by) " +
                "VALUES (?, ?, ?, 'KA', 'Flow Tenant Legal Name', ?) ON CONFLICT DO NOTHING",
                organizationId, storeId, "29FLOW" + suffix, userId);

        Long unitId = insert("INSERT INTO units (organization_id, code, name, decimal_scale, created_by) " +
                "VALUES (?, ?, ?, 2, ?)", organizationId, "U-" + suffix, "Piece " + suffix, userId);

        Long taxCategoryId = insert("INSERT INTO tax_categories (organization_id, code, name, created_by) VALUES (?, ?, ?, ?)",
                organizationId, "TC-" + suffix, "GST 18 " + suffix, userId);
        productId = insert("INSERT INTO products (organization_id, sku, name, product_type, tax_category_id, is_active, created_by) " +
                "VALUES (?, ?, ?, 'SIMPLE', ?, TRUE, ?)", organizationId, "SKU-" + suffix, "Flow product " + suffix,
                taxCategoryId, userId);
        jdbcTemplate.update("INSERT INTO tax_rates (tax_category_id, component, rate, valid_from, created_by) VALUES " +
                        "(?, 'CGST', 9.0000, DATE '2020-01-01', ?), (?, 'SGST', 9.0000, DATE '2020-01-01', ?)",
                taxCategoryId, userId, taxCategoryId, userId);

        productUnitId = insert("INSERT INTO product_units (product_id, unit_id, organization_id, conversion_factor, is_base, created_by) " +
                "VALUES (?, ?, ?, 1, TRUE, ?)", productId, unitId, organizationId, userId);

        Long priceListId = insert("INSERT INTO price_lists (organization_id, code, name, currency, is_active, created_by) " +
                "VALUES (?, ?, ?, 'INR', TRUE, ?)", organizationId, "PL-" + suffix, "Flow price list " + suffix, userId);
        jdbcTemplate.update("INSERT INTO price_list_items (price_list_id, product_id, product_unit_id, price) " +
                "VALUES (?, ?, ?, ?)", priceListId, productId, productUnitId, unitPrice);

        registerId = insert("INSERT INTO registers (organization_id, store_id, code, name, warehouse_id, cash_account_id, " +
                "default_price_list_id, is_active) VALUES (?, ?, ?, ?, ?, ?, ?, TRUE)",
                organizationId, storeId, "R-" + suffix, "Flow register " + suffix, warehouseId, cashAccountId, priceListId);

        registerSessionId = insert("INSERT INTO register_sessions (register_id, opened_by, opening_cash, status, business_date) " +
                "VALUES (?, ?, 0, 'OPEN', ?)", registerId, userId, LocalDate.now());

        cashPaymentMethodId = insert("INSERT INTO payment_methods (organization_id, code, name, method_type, " +
                "is_active, created_by) VALUES (?, ?, ?, 'CASH', TRUE, ?)",
                organizationId, "CASH-" + suffix, "Cash " + suffix, userId);

        // The sale posting is driven by the dedicated sales_ledger_mappings table, which the V525
        // accounting baseline deliberately leaves to tenant configuration, so map revenue/receivable here.
        jdbcTemplate.update("INSERT INTO sales_ledger_mappings (organization_id, revenue_account_id, output_cgst_account_id, receivable_account_id) " +
                "VALUES (?, ?, ?, ?) ON CONFLICT (organization_id) DO NOTHING",
                organizationId, revenueAccountId, outputCgstAccountId, receivableAccountId);

        jdbcTemplate.update("INSERT INTO inventory_balances (warehouse_id, product_id, product_unit_id, " +
                "quantity, reserved_quantity, updated_at) VALUES (?, ?, ?, 100, 0, now())",
                warehouseId, productId, productUnitId);
        balanceBefore = new BigDecimal("100");
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void completingACashSaleDecrementsInventoryPostsABalancedLedgerEntryAndFansOutTheOutboxEvent() {
        var sale = saleService.create(new SaleDto.CreateSaleRequest(
                storeId, registerId, registerSessionId, null, null, "REGULAR", "INR",
                "it-flow-" + UUID.randomUUID(), LocalDate.now(),
                List.of(new SaleDto.CreateSaleLineRequest(1, productId, null, null, productUnitId,
                        null, quantity, BigDecimal.ZERO, unitPrice, BigDecimal.ZERO, null, null, BigDecimal.ZERO)),
                null));

        // 2 units at 50.00 with 18% GST: subtotal 100.00, tax 18.00, grand total 118.00.
        BigDecimal grandTotal = sale.grandTotal();
        assertThat(grandTotal).isEqualByComparingTo(new BigDecimal("118.00"));

        SaleDto.CompletionResponse completion = saleService.complete(sale.id(),
                new SaleDto.CompletionRequest(0L, List.of(new SaleDto.PaymentAllocationRequest(
                        cashPaymentMethodId, grandTotal, null, null, "SUCCESS",
                        OffsetDateTime.now(), null))));

        assertThat(completion.sale().status()).isEqualTo("COMPLETED");
        Long saleId = completion.sale().id();

        // 1. Inventory balance decremented by the sold quantity, reservation released.
        BigDecimal quantityAfter = jdbcTemplate.queryForObject(
                "SELECT quantity FROM inventory_balances WHERE warehouse_id = ? AND product_id = ? AND product_unit_id = ?",
                BigDecimal.class, warehouseId, productId, productUnitId);
        assertThat(quantityAfter).isEqualByComparingTo(balanceBefore.subtract(quantity));
        BigDecimal reservedAfter = jdbcTemplate.queryForObject(
                "SELECT reserved_quantity FROM inventory_balances WHERE warehouse_id = ? AND product_id = ? AND product_unit_id = ?",
                BigDecimal.class, warehouseId, productId, productUnitId);
        assertThat(reservedAfter).isEqualByComparingTo(BigDecimal.ZERO);

        // 2. The accounting module posted a balanced journal entry for the sale:
        //    revenue + output tax on the credit side against the receivable on the debit side.
        List<String> ledgerFailures = jdbcTemplate.queryForList(
                "SELECT error_message FROM ledger_failures WHERE aggregate_type = 'SALE' AND aggregate_id = ?",
                String.class, saleId);
        Map<String, Object> posting = jdbcTemplate.queryForMap(
                "SELECT count(*) AS lines, COALESCE(sum(l.debit), 0) AS debits, COALESCE(sum(l.credit), 0) AS credits, max(e.status) AS status " +
                        "FROM journal_entries e JOIN journal_entry_lines l ON l.journal_entry_id = e.id " +
                        "WHERE e.source_type = 'SALE' AND e.source_id = ?",
                saleId);
        assertThat(((Number) posting.get("lines")).intValue())
                .as("sale journal lines; ledger failures: %s", ledgerFailures)
                .isGreaterThan(0);
        assertThat(((BigDecimal) posting.get("debits"))).isEqualByComparingTo(grandTotal);
        assertThat(((BigDecimal) posting.get("credits"))).isEqualByComparingTo(grandTotal);
        assertThat(posting.get("status")).isEqualTo("POSTED");

        // 3. The outbox event fanned out for downstream consumers.
        Integer outboxCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM outbox_events WHERE aggregate_type = 'SALE' AND aggregate_id = ? AND event_type = 'SALE_COMPLETED'",
                Integer.class, saleId);
        assertThat(outboxCount).isEqualTo(1);

        // The cash payment itself is persisted against the sale.
        Integer paymentCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM payments WHERE sale_id = ? AND amount = ?",
                Integer.class, saleId, grandTotal);
        assertThat(paymentCount).isEqualTo(1);
    }

    private Long insert(String sql, Object... args) {
        // Every seeded table is identity-based, so PostgreSQL's INSERT .. RETURNING id hands back
        // the generated key directly through the PostgreSQL JDBC driver.
        return jdbcTemplate.queryForObject(sql + " RETURNING id", Long.class, args);
    }
}
