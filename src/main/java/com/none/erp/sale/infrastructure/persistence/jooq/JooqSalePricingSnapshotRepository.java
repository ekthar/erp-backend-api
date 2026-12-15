package com.none.erp.sale.infrastructure.persistence.jooq;

import com.none.erp.sale.domain.repository.SalePricingSnapshotRepository;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSalePricingSnapshotRepository implements SalePricingSnapshotRepository {

    private final DSLContext dsl;

    public JooqSalePricingSnapshotRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void upsertSnapshot(Long organizationId, Long saleId, String pricingEngineVersion, String quoteJson) {
        dsl.insertInto(table("sale_pricing_snapshots"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("sale_id", Long.class), saleId)
                .set(field("pricing_engine_version", String.class), pricingEngineVersion)
                .set(field("quote_json", JSONB.class), JSONB.valueOf(quoteJson))
                .onConflict(field("sale_id")).doUpdate()
                .set(field("quote_json", JSONB.class), JSONB.valueOf(quoteJson))
                .set(field("captured_at"), OffsetDateTime.now())
                .execute();
    }
}
