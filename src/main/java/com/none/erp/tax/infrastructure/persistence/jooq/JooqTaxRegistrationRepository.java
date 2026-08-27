package com.none.erp.tax.infrastructure.persistence.jooq;

import com.none.erp.tax.domain.model.GstRegistration;
import com.none.erp.tax.domain.repository.TaxRegistrationRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqTaxRegistrationRepository implements TaxRegistrationRepository {

    private final DSLContext dsl;

    public JooqTaxRegistrationRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public GstRegistration create(Long organizationId, Long storeId, String gstin, String stateCode, String legalName) {
        Record record = dsl.insertInto(table("gst_registrations"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("gstin", String.class), gstin)
                .set(field("state_code", String.class), stateCode)
                .set(field("legal_name", String.class), legalName)
                .set(field("is_active", Boolean.class), true)
                .set(field("version", Long.class), 0L)
                .set(field("created_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .set(field("updated_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("GST registration was not created");
        }
        return findById(organizationId, record.get(field("id", Long.class))).orElseThrow();
    }

    @Override
    public Optional<GstRegistration> findById(Long organizationId, Long id) {
        return dsl.select()
                .from(table("gst_registrations"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::map);
    }

    @Override
    public List<GstRegistration> findAllByOrganizationId(Long organizationId) {
        return dsl.select()
                .from(table("gst_registrations"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("id", Long.class).desc())
                .fetch(this::map);
    }

    @Override
    public boolean deactivate(Long organizationId, Long id, Long expectedVersion) {
        return dsl.update(table("gst_registrations"))
                .set(field("is_active", Boolean.class), false)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute() == 1;
    }

    @Override
    public Optional<String> findActiveStateCode(Long organizationId, Long storeId, Long registrationId) {
        return dsl.select(field("state_code", String.class))
                .from(table("gst_registrations"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("store_id", Long.class).eq(storeId))
                .and(field("id", Long.class).eq(registrationId))
                .and(field("is_active", Boolean.class).eq(true))
                .fetchOptional(field("state_code", String.class));
    }

    @Override
    public Optional<String> findActiveStateCodeByStore(Long organizationId, Long storeId) {
        return dsl.select(field("state_code", String.class))
                .from(table("gst_registrations"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("store_id", Long.class).eq(storeId))
                .and(field("is_active", Boolean.class).eq(true))
                .orderBy(field("id", Long.class))
                .limit(1)
                .fetchOptional(field("state_code", String.class));
    }

    private GstRegistration map(Record record) {
        return new GstRegistration(
                record.get(field("id", Long.class)),
                record.get(field("organization_id", Long.class)),
                record.get(field("store_id", Long.class)),
                record.get(field("gstin", String.class)),
                record.get(field("state_code", String.class)),
                record.get(field("legal_name", String.class)),
                Boolean.TRUE.equals(record.get(field("is_active", Boolean.class))),
                record.get(field("version", Long.class)),
                record.get(field("created_by", Long.class)),
                record.get(field("updated_by", Long.class)));
    }
}
