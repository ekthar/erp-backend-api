package com.jvjhs.erp.tax.application.service;

import com.jvjhs.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import com.jvjhs.erp.tax.application.dto.TaxDto;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Service
public class TaxConfigurationService {

    private static final List<String> TAX_COMPONENTS = List.of("CGST", "SGST", "IGST", "CESS");

    private final DSLContext dsl;

    public TaxConfigurationService(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Transactional
    public TaxDto.RegistrationResponse createRegistration(TaxDto.RegistrationRequest request) {
        Long organizationId = organizationId();
        String gstin = normalize(request.gstin());
        if (!gstin.matches("[0-9A-Z]{15}")) {
            throw new IllegalArgumentException("GSTIN must contain 15 alphanumeric characters");
        }
        if (!storeBelongsToOrganization(organizationId, request.storeId())) {
            throw new IllegalArgumentException("Store does not belong to organization");
        }

        Record record = dsl.insertInto(table("gst_registrations"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), request.storeId())
                .set(field("gstin", String.class), gstin)
                .set(field("state_code", String.class), normalize(request.stateCode()))
                .set(field("legal_name", String.class), request.legalName().trim())
                .set(field("is_active", Boolean.class), true)
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("GST registration was not created");
        }
        return registration(record.get(field("id", Long.class)));
    }

    @Transactional(readOnly = true)
    public List<TaxDto.RegistrationResponse> registrations() {
        Long organizationId = organizationId();
        return dsl.select()
                .from(table("gst_registrations"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("id", Long.class).desc())
                .fetch(this::mapRegistration);
    }

    @Transactional
    public void deactivateRegistration(Long id, Long expectedVersion) {
        Long organizationId = organizationId();
        int updated = dsl.update(table("gst_registrations"))
                .set(field("is_active", Boolean.class), false)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        if (updated == 0) {
            throw new IllegalStateException("GST registration was not found or version changed");
        }
    }

    @Transactional
    public TaxDto.CategoryResponse createCategory(TaxDto.CategoryRequest request) {
        Long organizationId = organizationId();
        String code = normalize(request.code());
        if (dsl.fetchExists(dsl.selectOne()
                .from(table("tax_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).eq(code)))) {
            throw new IllegalStateException("Tax category code already exists");
        }

        Record record = dsl.insertInto(table("tax_categories"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("code", String.class), code)
                .set(field("name", String.class), request.name().trim())
                .set(field("hsn_sac", String.class), request.hsnSac())
                .set(field("is_active", Boolean.class), true)
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Tax category was not created");
        }
        return category(record.get(field("id", Long.class)));
    }

    @Transactional(readOnly = true)
    public List<TaxDto.CategoryResponse> categories() {
        Long organizationId = organizationId();
        return dsl.select()
                .from(table("tax_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("id", Long.class).desc())
                .fetch(this::mapCategory);
    }

    @Transactional
    public void deactivateCategory(Long id, Long expectedVersion) {
        Long organizationId = organizationId();
        int updated = dsl.update(table("tax_categories"))
                .set(field("is_active", Boolean.class), false)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        if (updated == 0) {
            throw new IllegalStateException("Tax category was not found or version changed");
        }
    }

    @Transactional
    public TaxDto.RateResponse createRate(TaxDto.RateRequest request) {
        Long organizationId = organizationId();
        String component = normalize(request.component());
        if (!TAX_COMPONENTS.contains(component)) {
            throw new IllegalArgumentException("Unsupported tax component");
        }
        if (!activeCategoryExists(organizationId, request.categoryId())) {
            throw new IllegalArgumentException("Tax category is not active for organization");
        }
        if (request.validTo() != null && !request.validTo().isAfter(request.validFrom())) {
            throw new IllegalArgumentException("validTo must be after validFrom");
        }
        if (rateOverlaps(request, component)) {
            throw new IllegalStateException("Tax rate validity overlaps an existing rate");
        }

        Record record = dsl.insertInto(table("tax_rates"))
                .set(field("tax_category_id", Long.class), request.categoryId())
                .set(field("component", String.class), component)
                .set(field("rate", BigDecimal.class), request.rate().setScale(4))
                .set(field("valid_from", LocalDate.class), request.validFrom())
                .set(field("valid_to", LocalDate.class), request.validTo())
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Tax rate was not created");
        }
        return rate(record.get(field("id", Long.class)));
    }

    @Transactional(readOnly = true)
    public List<TaxDto.RateResponse> rates(Long categoryId) {
        Long organizationId = organizationId();
        var categoryIdField = field("tax_rates.tax_category_id", Long.class);
        var categoryCondition = categoryId == null
                ? field("tax_categories.id", Long.class).isNotNull()
                : field("tax_categories.id", Long.class).eq(categoryId);
        return dsl.select()
                .from(table("tax_rates"))
                .join(table("tax_categories"))
                .on(field("tax_rates.tax_category_id", Long.class)
                        .eq(field("tax_categories.id", Long.class)))
                .where(field("tax_categories.organization_id", Long.class).eq(organizationId))
                .and(categoryCondition)
                .orderBy(field("tax_rates.id", Long.class).desc())
                .fetch(record -> new TaxDto.RateResponse(
                        record.get(field("tax_rates.id", Long.class)),
                        record.get(categoryIdField),
                        record.get(field("tax_rates.component", String.class)),
                        record.get(field("tax_rates.rate", BigDecimal.class)),
                        record.get(field("tax_rates.valid_from", LocalDate.class)),
                        record.get(field("tax_rates.valid_to", LocalDate.class)),
                        record.get(field("tax_rates.version", Long.class))));
    }

    private boolean storeBelongsToOrganization(Long organizationId, Long storeId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(table("stores"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(storeId)));
    }

    private boolean activeCategoryExists(Long organizationId, Long categoryId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(table("tax_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(categoryId))
                .and(field("is_active", Boolean.class).eq(true)));
    }

    private boolean rateOverlaps(TaxDto.RateRequest request, String component) {
        LocalDate exclusiveEnd = request.validTo() == null ? LocalDate.MAX : request.validTo();
        return dsl.fetchExists(dsl.selectOne()
                .from(table("tax_rates"))
                .where(field("tax_category_id", Long.class).eq(request.categoryId()))
                .and(field("component", String.class).eq(component))
                .and(field("valid_from", LocalDate.class).lt(exclusiveEnd))
                .and(field("valid_to", LocalDate.class).isNull()
                        .or(field("valid_to", LocalDate.class).gt(request.validFrom()))));
    }

    private TaxDto.RegistrationResponse registration(Long id) {
        return dsl.select()
                .from(table("gst_registrations"))
                .where(field("organization_id", Long.class).eq(organizationId()))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::mapRegistration)
                .orElseThrow();
    }

    private TaxDto.RegistrationResponse mapRegistration(Record record) {
        return new TaxDto.RegistrationResponse(
                record.get(field("id", Long.class)),
                record.get(field("store_id", Long.class)),
                record.get(field("gstin", String.class)),
                record.get(field("state_code", String.class)),
                record.get(field("legal_name", String.class)),
                Boolean.TRUE.equals(record.get(field("is_active", Boolean.class))),
                record.get(field("version", Long.class)));
    }

    private TaxDto.CategoryResponse category(Long id) {
        return dsl.select()
                .from(table("tax_categories"))
                .where(field("organization_id", Long.class).eq(organizationId()))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::mapCategory)
                .orElseThrow();
    }

    private TaxDto.CategoryResponse mapCategory(Record record) {
        return new TaxDto.CategoryResponse(
                record.get(field("id", Long.class)),
                record.get(field("code", String.class)),
                record.get(field("name", String.class)),
                record.get(field("hsn_sac", String.class)),
                Boolean.TRUE.equals(record.get(field("is_active", Boolean.class))),
                record.get(field("version", Long.class)));
    }

    private TaxDto.RateResponse rate(Long id) {
        return dsl.select()
                .from(table("tax_rates"))
                .where(field("id", Long.class).eq(id))
                .fetchOptional(record -> new TaxDto.RateResponse(
                        record.get(field("id", Long.class)),
                        record.get(field("tax_category_id", Long.class)),
                        record.get(field("component", String.class)),
                        record.get(field("rate", BigDecimal.class)),
                        record.get(field("valid_from", LocalDate.class)),
                        record.get(field("valid_to", LocalDate.class)),
                        record.get(field("version", Long.class))))
                .orElseThrow();
    }

    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private String normalize(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }
}
