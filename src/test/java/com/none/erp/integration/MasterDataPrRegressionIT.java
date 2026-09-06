package com.none.erp.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.TestcontainersConfiguration;
import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.application.service.AccountingService;
import com.none.erp.coupon.application.dto.CouponDto;
import com.none.erp.coupon.application.service.CouponService;
import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.application.service.CustomerAddressService;
import com.none.erp.customer.application.service.CustomerService;
import com.none.erp.pricing.application.dto.PromotionDto;
import com.none.erp.pricing.application.service.PromotionService;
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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Master-data regression coverage for the PR feedback issues:
 * <ul>
 *   <li>#65 — POST /customers used to log an internal exception from the ambiguous
 *       created_at/updated_at columns of the parties+customers join while responding 201;
 *       creation must return a fully mapped customer (party audit columns, not nulls).</li>
 *   <li>#79 — party_addresses now carries an optional country column next to country_code.</li>
 *   <li>#75/#76 — promotion CREATE/UPDATE audit payloads must be valid JSON objects in
 *       audit_logs (the "Promotion" toString payload used to fail the JSONB insert and
 *       roll the business transaction back).</li>
 *   <li>#77 — coupons.created_by is NOT NULL (V524) and must be populated from the
 *       authenticated context.</li>
 *   <li>#80 — POST /accounts with the reported payload must not 500.</li>
 * </ul>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class MasterDataPrRegressionIT {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired private CustomerService customerService;
    @Autowired private CustomerAddressService customerAddressService;
    @Autowired private PromotionService promotionService;
    @Autowired private CouponService couponService;
    @Autowired private AccountingService accountingService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long organizationId;
    private Long userId;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @BeforeEach
    void seedMinimalTenant() {
        List<Long> orgs = jdbcTemplate.queryForList("SELECT id FROM organizations ORDER BY id LIMIT 1", Long.class);
        List<Long> users = jdbcTemplate.queryForList("SELECT id FROM users ORDER BY id LIMIT 1", Long.class);
        Assumptions.assumeTrue(!orgs.isEmpty() && !users.isEmpty(), "Seeded org and user required");
        organizationId = orgs.getFirst();
        userId = users.getFirst();
        CurrentUserContext.set(userId, organizationId, List.of("ORG_ADMIN"));
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    // --- #65: customer creation must not throw while returning the mapped customer ---

    @Test
    void customerCreationReturnsFullyMappedCustomerAndWritesValidJsonAudit() {
        String code = "CUST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        CustomerDto.CustomerResponse created = customerService.create(new CustomerDto.CreateCustomerRequest(
                code, "Acme Legal", "Acme", null, null, null, null,
                new BigDecimal("100.00"), 30, "B2C", null, null, null));

        // The parties+customers join mapping resolved the audit columns (no ambiguous
        // created_at/created_by lookups) and the audit snapshot is valid JSON.
        assertThat(created.createdAt()).isNotNull();
        assertThat(created.updatedAt()).isNotNull();
        assertThat(created.code()).isEqualTo(code);

        Map<String, Object> party = jdbcTemplate.queryForMap(
                "SELECT created_by, updated_by FROM parties WHERE id = ?", created.id());
        assertThat(((Number) party.get("created_by")).longValue()).isEqualTo(userId);
        assertThat(((Number) party.get("updated_by")).longValue()).isEqualTo(userId);

        assertThatAuditRowIsJsonObject("CUSTOMER", created.id());
    }

    // --- #79: optional country on party_addresses ----------------------------------

    @Test
    void customerAddressStoresAndReturnsCountryAlongsideCountryCode() {
        String code = "ADDR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        CustomerDto.CustomerResponse customer = customerService.create(new CustomerDto.CreateCustomerRequest(
                code, "Acme Legal", "Acme", null, null, null, null,
                new BigDecimal("100.00"), 30, "B2C", null, null, null));

        CustomerDto.AddressResponse address = customerAddressService.addAddress(customer.id(),
                new CustomerDto.CreateAddressRequest("SHIPPING", "1 Main", null, "Bengaluru",
                        "Karnataka", "KA", "560001", "IN", "India", true));

        assertThat(address.country()).isEqualTo("India");
        assertThat(address.countryCode()).isEqualTo("IN");
        String country = jdbcTemplate.queryForObject(
                "SELECT country FROM party_addresses WHERE id = ?", String.class, address.id());
        assertThat(country).isEqualTo("India");

        // Updating without a country clears it; country_code behavior is untouched.
        CustomerDto.AddressResponse updated = customerAddressService.updateAddress(customer.id(), address.id(),
                new CustomerDto.UpdateAddressRequest("SHIPPING", "1 Main", null, "Bengaluru",
                        "Karnataka", "KA", "560001", "IN", null, false, address.version()));
        assertThat(updated.country()).isNull();
        assertThat(updated.countryCode()).isEqualTo("IN");
    }

    // --- #75/#76: promotion audits are JSON objects, and create/update succeed ------

    @Test
    void promotionCreateAndUpdateWriteValidJsonAuditSnapshots() {
        String code = "PROMO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        OffsetDateTime from = OffsetDateTime.now().minusDays(1);
        OffsetDateTime to = OffsetDateTime.now().plusDays(30);

        PromotionDto.PromotionResponse created = promotionService.create(new PromotionDto.CreatePromotionRequest(
                code, "Flow promotion", "PERCENTAGE", 1, from, to, false, "BEST_ONLY", null, null,
                List.of(), List.of(new PromotionDto.RewardRequest(
                        "PERCENTAGE", null, new BigDecimal("10.00"), null, null, null))));
        assertThat(created.id()).isNotNull();
        assertThatAuditRowIsJsonObject("PROMOTION", created.id());

        promotionService.update(created.id(), new PromotionDto.UpdatePromotionRequest(
                "Flow promotion renamed", 2, from, to, false, "BEST_ONLY", null, true, created.version(),
                null, List.of(), List.of()));
        assertThatAuditRowIsJsonObject("PROMOTION", created.id());
        Map<String, Object> auditRow = jdbcTemplate.queryForMap(
                "SELECT action, after_json FROM audit_logs WHERE entity_type = 'PROMOTION' AND entity_id = ? " +
                        "ORDER BY id DESC LIMIT 1", created.id());
        assertThat(auditRow.get("action")).isEqualTo("UPDATE");
    }

    // --- #77: coupon created_by comes from the authenticated context -----------------

    @Test
    void couponCreationPopulatesCreatedByFromTheCurrentUser() {
        String code = "CPN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        CouponDto.CouponResponse created = couponService.create(new CouponDto.CreateCouponRequest(
                code, null, OffsetDateTime.now().minusDays(1), OffsetDateTime.now().plusDays(30)));
        assertThat(created.id()).isNotNull();

        Long createdBy = jdbcTemplate.queryForObject(
                "SELECT created_by FROM coupons WHERE id = ?", Long.class, created.id());
        assertThat(createdBy).isEqualTo(userId);
    }

    // --- #80: the reported account creation payload must not 500 ---------------------

    @Test
    void accountCreationWithTheReportedPayloadSucceeds() {
        Long groupId = jdbcTemplate.queryForObject(
                "SELECT id FROM account_groups WHERE organization_id = ? ORDER BY id LIMIT 1", Long.class, organizationId);
        Assumptions.assumeTrue(groupId != null, "Seeded account group required");

        AccountingDto.AccountResponse created = accountingService.createAccount(new AccountingDto.CreateAccountRequest(
                groupId, "CASH", "Cash", "Cash Account", "INR", true));

        assertThat(created.id()).isNotNull();
        assertThat(created.accountType()).isEqualTo("CASH ACCOUNT");
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT account_type, currency, is_control_account, created_by FROM accounts WHERE id = ?", created.id());
        assertThat(row.get("account_type")).isEqualTo("CASH ACCOUNT");
        assertThat(row.get("currency")).isEqualTo("INR");
        assertThat(row.get("is_control_account")).isEqualTo(true);
        assertThat(((Number) row.get("created_by")).longValue()).isEqualTo(userId);
    }

    private void assertThatAuditRowIsJsonObject(String entityType, Long entityId) {
        String afterJson = jdbcTemplate.queryForObject(
                "SELECT after_json::text FROM audit_logs WHERE entity_type = ? AND entity_id = ? " +
                        "ORDER BY id DESC LIMIT 1", String.class, entityType, entityId);
        Assumptions.assumeTrue(afterJson != null, "Audit row expected");
        try {
            assertThat(MAPPER.readTree(afterJson).isObject())
                    .as("audit payload for %s must be a JSON object, was: %s", entityType, afterJson)
                    .isTrue();
        } catch (Exception e) {
            throw new IllegalStateException("Audit payload is not valid JSON: " + afterJson, e);
        }
    }
}
