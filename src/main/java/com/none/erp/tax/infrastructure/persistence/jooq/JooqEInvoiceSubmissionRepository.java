package com.none.erp.tax.infrastructure.persistence.jooq;

import com.none.erp.tax.domain.model.EInvoiceSubmission;
import com.none.erp.tax.domain.model.EInvoiceSubmissionStatus;
import com.none.erp.tax.domain.repository.EInvoiceSubmissionRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqEInvoiceSubmissionRepository implements EInvoiceSubmissionRepository {

    private final DSLContext dsl;

    public JooqEInvoiceSubmissionRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<EInvoiceSubmission> findByIdempotencyKey(Long organizationId, String idempotencyKey) {
        return dsl.select()
                .from(table("e_invoice_submissions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("idempotency_key", String.class).eq(idempotencyKey))
                .fetchOptional(this::map);
    }

    @Override
    public Optional<EInvoiceSubmission> findByTaxDocumentId(Long organizationId, Long taxDocumentId) {
        return dsl.select()
                .from(table("e_invoice_submissions"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("tax_document_id", Long.class).eq(taxDocumentId))
                .fetchOptional(this::map);
    }

    @Override
    public EInvoiceSubmission create(Long organizationId, Long taxDocumentId, String idempotencyKey) {
        dsl.insertInto(table("e_invoice_submissions"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("tax_document_id", Long.class), taxDocumentId)
                .set(field("idempotency_key", String.class), idempotencyKey)
                .set(field("status", String.class), EInvoiceSubmissionStatus.PENDING.code())
                .execute();
        return findByTaxDocumentId(organizationId, taxDocumentId).orElseThrow();
    }

    @Override
    public void updateResult(Long id, String status, String irn, String ackNumber, OffsetDateTime ackAt,
                             String signedQr, String responseJson, String errorMessage, int attemptCount) {
        var update = dsl.update(table("e_invoice_submissions"))
                .set(field("status", String.class), status)
                .set(field("irn", String.class), irn)
                .set(field("ack_number", String.class), ackNumber)
                .set(field("ack_at", OffsetDateTime.class), ackAt)
                .set(field("signed_qr", String.class), signedQr)
                .set(field("error_message", String.class), errorMessage)
                .set(field("attempt_count", Integer.class), attemptCount)
                .set(field("last_attempt_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("response_json", JSONB.class), responseJson == null ? null : JSONB.valueOf(responseJson));
        update.where(field("id", Long.class).eq(id)).execute();
    }

    private EInvoiceSubmission map(Record record) {
        return new EInvoiceSubmission(
                record.get(field("id", Long.class)),
                record.get(field("tax_document_id", Long.class)),
                record.get(field("idempotency_key", String.class)),
                record.get(field("status", String.class)),
                record.get(field("irn", String.class)),
                record.get(field("ack_number", String.class)),
                record.get(field("ack_at", OffsetDateTime.class)),
                record.get(field("signed_qr", String.class)),
                record.get(field("response_json", JSONB.class)) == null ? null : record.get(field("response_json", JSONB.class)).data(),
                record.get(field("error_message", String.class)),
                record.get(field("attempt_count", Integer.class)));
    }

    @Override
    public boolean claimForSubmission(Long id, OffsetDateTime staleBefore) {
        return dsl.update(table("e_invoice_submissions"))
                .set(field("status", String.class), EInvoiceSubmissionStatus.SUBMITTING.code())
                .set(field("last_attempt_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .where(field("id", Long.class).eq(id))
                .and(field("status", String.class)
                        .in(EInvoiceSubmissionStatus.PENDING.code(), EInvoiceSubmissionStatus.RETRYABLE_FAILURE.code())
                        .or(field("status", String.class).eq(EInvoiceSubmissionStatus.SUBMITTING.code())
                                .and(field("last_attempt_at", OffsetDateTime.class)
                                        .le(staleBefore))))
                .execute() == 1;
    }
}
