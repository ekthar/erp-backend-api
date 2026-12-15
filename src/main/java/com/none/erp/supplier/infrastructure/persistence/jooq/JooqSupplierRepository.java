package com.none.erp.supplier.infrastructure.persistence.jooq;

import com.none.erp.shared.infrastructure.crypto.PiiCryptoService;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.supplier.domain.model.Supplier;
import com.none.erp.supplier.domain.repository.SupplierRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSupplierRepository implements SupplierRepository {

    private static final Table<Record> PARTIES = table("parties");
    private static final Table<Record> SUPPLIERS = table("suppliers");

    private final DSLContext dsl;
    private final PiiCryptoService piiCryptoService;

    public JooqSupplierRepository(DSLContext dsl, PiiCryptoService piiCryptoService) {
        this.dsl = dsl;
        this.piiCryptoService = piiCryptoService;
    }

    @Override
    public boolean codeExists(Long organizationId, String code, Long excludingId) {
        Condition condition = field("organization_id", Long.class).eq(organizationId)
                .and(field("code", String.class).eq(code));
        if (excludingId != null) {
            condition = condition.and(field("id", Long.class).ne(excludingId));
        }
        return dsl.fetchExists(dsl.selectOne().from(PARTIES).where(condition));
    }

    @Override
    public Supplier create(Supplier supplier) {
        Record party = dsl.insertInto(PARTIES)
                .set(field("organization_id", Long.class), supplier.getOrganizationId())
                .set(field("party_type", String.class), "SUPPLIER")
                .set(field("code", String.class), supplier.getCode())
                .set(field("legal_name", String.class), supplier.getLegalName())
                .set(field("display_name", String.class), supplier.getDisplayName())
                .set(field("tax_number", String.class), supplier.getTaxNumber())
                // Phone/email are PII: sealed with AES-256-GCM before they touch the database
                // (plaintext in DEGRADED mode when no key is configured).
                .set(field("phone", String.class), piiCryptoService.encrypt(supplier.getPhone()))
                .set(field("email", String.class), piiCryptoService.encrypt(supplier.getEmail()))
                .set(field("is_active", Boolean.class), supplier.isActive())
                .set(field("created_at", OffsetDateTime.class), supplier.getCreatedAt())
                .set(field("updated_at", OffsetDateTime.class), supplier.getUpdatedAt())
                .set(field("created_by", Long.class), supplier.getCreatedBy())
                .set(field("updated_by", Long.class), supplier.getUpdatedBy())
                .returning(field("id", Long.class))
                .fetchOne();
        if (party == null) {
            throw new IllegalStateException("Supplier party was not created");
        }
        Long id = party.get(field("id", Long.class));
        dsl.insertInto(SUPPLIERS)
                .set(field("party_id", Long.class), id)
                .set(field("supplier_code", String.class), supplier.getSupplierCode())
                .set(field("payment_terms_days", Integer.class), supplier.getPaymentTermsDays())
                .set(field("credit_limit", BigDecimal.class), supplier.getCreditLimit())
                .set(field("supplier_type", String.class), supplier.getSupplierType())
                .set(field("bill_wise_enabled", Boolean.class), supplier.isBillWiseEnabled())
                .set(field("route_code", String.class), supplier.getRouteCode())
                .set(field("created_at", OffsetDateTime.class), supplier.getCreatedAt())
                .set(field("updated_at", OffsetDateTime.class), supplier.getUpdatedAt())
                .set(field("version", Long.class), 0L)
                .execute();
        return findById(supplier.getOrganizationId(), id)
                .orElseThrow(() -> new IllegalStateException("Supplier was not reloaded"));
    }

    @Override
    public Optional<Supplier> findById(Long organizationId, Long id) {
        return dsl.select()
                .from(PARTIES)
                .join(SUPPLIERS)
                .on(field("parties.id", Long.class).eq(field("suppliers.party_id", Long.class)))
                .where(JooqConditions.organizationScope(field("parties.organization_id", Long.class), organizationId))
                .and(field("parties.id", Long.class).eq(id))
                .and(field("parties.party_type", String.class).eq("SUPPLIER"))
                .fetchOptional(this::mapSupplier);
    }

    @Override
    public List<Supplier> findAll(Long organizationId, String search, Boolean active, int limit, int offset) {
        return dsl.select()
                .from(PARTIES)
                .join(SUPPLIERS)
                .on(field("parties.id", Long.class).eq(field("suppliers.party_id", Long.class)))
                .where(supplierCondition(organizationId, search, active))
                .orderBy(field("parties.id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapSupplier);
    }

    @Override
    public long count(Long organizationId, String search, Boolean active) {
        Long count = dsl.selectCount()
                .from(PARTIES)
                .join(SUPPLIERS)
                .on(field("parties.id", Long.class).eq(field("suppliers.party_id", Long.class)))
                .where(supplierCondition(organizationId, search, active))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public Optional<Supplier> update(Supplier supplier, Long expectedVersion) {
        int partyUpdated = dsl.update(PARTIES)
                .set(field("legal_name", String.class), supplier.getLegalName())
                .set(field("display_name", String.class), supplier.getDisplayName())
                .set(field("tax_number", String.class), supplier.getTaxNumber())
                .set(field("phone", String.class), piiCryptoService.encrypt(supplier.getPhone()))
                .set(field("email", String.class), piiCryptoService.encrypt(supplier.getEmail()))
                .set(field("updated_at", OffsetDateTime.class), supplier.getUpdatedAt())
                .set(field("updated_by", Long.class), supplier.getUpdatedBy())
                .where(field("id", Long.class).eq(supplier.getId()))
                .and(field("organization_id", Long.class).eq(supplier.getOrganizationId()))
                .and(field("party_type", String.class).eq("SUPPLIER"))
                .execute();
        if (partyUpdated == 0) {
            return Optional.empty();
        }
        int updated = dsl.update(SUPPLIERS)
                .set(field("supplier_code", String.class), supplier.getSupplierCode())
                .set(field("payment_terms_days", Integer.class), supplier.getPaymentTermsDays())
                .set(field("credit_limit", BigDecimal.class), supplier.getCreditLimit())
                .set(field("supplier_type", String.class), supplier.getSupplierType())
                .set(field("bill_wise_enabled", Boolean.class), supplier.isBillWiseEnabled())
                .set(field("route_code", String.class), supplier.getRouteCode())
                .set(field("updated_at", OffsetDateTime.class), supplier.getUpdatedAt())
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("party_id", Long.class).eq(supplier.getId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 0
                ? Optional.empty()
                : findById(supplier.getOrganizationId(), supplier.getId());
    }

    @Override
    public Optional<Supplier> updateStatus(Long organizationId, Long id, boolean active, Long expectedVersion) {
        OffsetDateTime now = OffsetDateTime.now();
        int supplierUpdated = dsl.update(SUPPLIERS)
                .set(field("updated_at", OffsetDateTime.class), now)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("party_id", Long.class).eq(id))
                .and(field("version", Long.class).eq(expectedVersion))
                .and(field("party_id", Long.class).in(dsl.select(field("id", Long.class)).from(PARTIES)
                        .where(field("organization_id", Long.class).eq(organizationId))
                        .and(field("party_type", String.class).eq("SUPPLIER"))))
                .execute();
        if (supplierUpdated == 0) {
            return Optional.empty();
        }
        int partyUpdated = dsl.update(PARTIES)
                .set(field("is_active", Boolean.class), active)
                .set(field("updated_at", OffsetDateTime.class), now)
                .set(field("updated_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("party_type", String.class).eq("SUPPLIER"))
                .execute();
        return partyUpdated == 0 ? Optional.empty() : findById(organizationId, id);
    }

    private Condition supplierCondition(Long organizationId, String search, Boolean active) {
        Condition condition = JooqConditions.organizationScope(
                        field("parties.organization_id", Long.class), organizationId)
                .and(field("parties.party_type", String.class).eq("SUPPLIER"));
        if (active != null) {
            condition = condition.and(field("parties.is_active", Boolean.class).eq(active));
        }
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim()
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_") + "%";
            condition = condition.and(field("parties.code", String.class).likeIgnoreCase(pattern)
                    .or(field("parties.display_name", String.class).likeIgnoreCase(pattern))
                    .or(field("parties.phone", String.class).likeIgnoreCase(pattern))
                    .or(field("parties.email", String.class).likeIgnoreCase(pattern)));
        }
        return condition;
    }

    private Supplier mapSupplier(Record record) {
        // NOTE: join rows carry unqualified names ("id", not "parties.id"); qualified lookups
        // throw "Field ... is not contained in row type" (HTTP 500). Suppliers is joined second,
        // so plain lookups resolve to parties columns except supplier-specific ones.
        Long id = record.get(field("id", Long.class));
        return new Supplier(
                id,
                record.get(field("organization_id", Long.class)),
                record.get(field("code", String.class)),
                record.get(field("legal_name", String.class)),
                record.get(field("display_name", String.class)),
                record.get(field("tax_number", String.class)),
                // Rows written before encryption carry raw plaintext; decrypt() passes
                // anything that is not a valid AES-GCM envelope through unchanged.
                piiCryptoService.decrypt(record.get(field("phone", String.class))),
                piiCryptoService.decrypt(record.get(field("email", String.class))),
                record.get(field("supplier_code", String.class)),
                record.get(field("payment_terms_days", Integer.class)),
                record.get(field("credit_limit", BigDecimal.class)),
                record.get(field("supplier_type", String.class)),
                Boolean.TRUE.equals(record.get(field("bill_wise_enabled", Boolean.class))),
                record.get(field("route_code", String.class)),
                Boolean.TRUE.equals(record.get(field("is_active", Boolean.class))),
                record.get(field("version", Long.class)),
                record.get(field("created_at", OffsetDateTime.class)),
                record.get(field("updated_at", OffsetDateTime.class)),
                record.get(field("created_by", Long.class)),
                record.get(field("updated_by", Long.class)));
    }
}
