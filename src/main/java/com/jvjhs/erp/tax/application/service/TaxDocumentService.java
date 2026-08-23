package com.jvjhs.erp.tax.application.service;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

import com.jvjhs.erp.shared.infrastructure.audit.AuditLogWriter;
import com.jvjhs.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import com.jvjhs.erp.tax.application.dto.TaxDto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Optional;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaxDocumentService {
  private final DSLContext dsl;
  private final TaxService taxService;
  private final ObjectProvider<EInvoiceProvider> provider;
  private final AuditLogWriter audit;

  public TaxDocumentService(
      DSLContext dsl,
      TaxService taxService,
      ObjectProvider<EInvoiceProvider> provider,
      AuditLogWriter audit) {
    this.dsl = dsl;
    this.taxService = taxService;
    this.provider = provider;
    this.audit = audit;
  }

  @Transactional
  public TaxDto.DocumentResponse create(TaxDto.DocumentCreateRequest request) {
    Long org = org();
    Record sale =
        dsl.select(
                field("store_id", Long.class),
                field("customer_id", Long.class),
                field("business_date", LocalDate.class),
                field("status", String.class))
            .from(table("sales"))
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(request.saleId()))
            .fetchOne();
    if (sale == null) throw new IllegalArgumentException("Sale not found: " + request.saleId());
    if (!"COMPLETED".equals(sale.get(field("status", String.class)))) {
      throw new IllegalStateException("A tax document can only be created for a completed sale");
    }
    Long storeId = sale.get(field("store_id", Long.class));
    Record registration =
        dsl.select(field("state_code", String.class))
            .from(table("gst_registrations"))
            .where(field("organization_id", Long.class).eq(org))
            .and(field("store_id", Long.class).eq(storeId))
            .and(field("id", Long.class).eq(request.registrationId()))
            .and(field("is_active", Boolean.class).eq(true))
            .fetchOne();
    if (registration == null)
      throw new IllegalArgumentException(
          "GST registration is not active for this organization and store");
    if (dsl.fetchExists(
        dsl.selectOne()
            .from(table("tax_documents"))
            .where(field("organization_id", Long.class).eq(org))
            .and(field("sale_id", Long.class).eq(request.saleId()))))
      throw new IllegalStateException("A tax document already exists for sale " + request.saleId());
    TaxDto.CalculateResponse calculation =
        taxService.calculate(
            new TaxDto.CalculateRequest(
                registration.get(field("state_code", String.class)),
                request.placeOfSupplyState(),
                false,
                request.lines().stream()
                    .map(
                        line ->
                            new TaxDto.Line(
                                line.productId(),
                                line.hsnSac(),
                                line.categoryCode(),
                                line.taxableAmount(),
                                line.gstRate(),
                                line.cessRate()))
                    .toList()));
    String invoiceNumber =
        nextInvoiceNumber(
            org,
            storeId,
            request.registrationId(),
            sale.get(field("business_date", LocalDate.class)));
    Record document =
        dsl.insertInto(table("tax_documents"))
            .set(field("organization_id", Long.class), org)
            .set(field("store_id", Long.class), storeId)
            .set(field("customer_id", Long.class), sale.get(field("customer_id", Long.class)))
            .set(field("sale_id", Long.class), request.saleId())
            .set(field("document_type", String.class), "TAX_INVOICE")
            .set(field("invoice_number", String.class), invoiceNumber)
            .set(
                field("place_of_supply_state", String.class),
                request.placeOfSupplyState().trim().toUpperCase(Locale.ROOT))
            .set(field("total_taxable_amount", BigDecimal.class), calculation.taxableAmount())
            .set(field("total_tax_amount", BigDecimal.class), calculation.totalTax())
            .set(field("status", String.class), "GENERATED")
            .set(field("version", Long.class), 0L)
            .returning(field("id", Long.class))
            .fetchOne();
    if (document == null) throw new IllegalStateException("Tax document was not created");
    Long documentId = document.get(field("id", Long.class));
    for (TaxDto.LineResult line : calculation.lines())
      dsl.insertInto(table("tax_document_lines"))
          .set(field("tax_document_id", Long.class), documentId)
          .set(field("line_no", Integer.class), calculation.lines().indexOf(line) + 1)
          .set(field("product_id", Long.class), line.productId())
          .set(field("hsn_sac", String.class), line.hsnSac())
          .set(field("tax_category_code", String.class), line.categoryCode())
          .set(field("taxable_amount", BigDecimal.class), line.taxableAmount())
          .set(field("cgst_rate", BigDecimal.class), line.cgstRate())
          .set(field("cgst_amount", BigDecimal.class), line.cgst())
          .set(field("sgst_rate", BigDecimal.class), line.sgstRate())
          .set(field("sgst_amount", BigDecimal.class), line.sgst())
          .set(field("igst_rate", BigDecimal.class), line.igstRate())
          .set(field("igst_amount", BigDecimal.class), line.igst())
          .set(field("cess_rate", BigDecimal.class), line.cessRate())
          .set(field("cess_amount", BigDecimal.class), line.cess())
          .execute();
    event(documentId, "CREATED", null, null, "Tax document generated");
    audit.write(org, user(), "TAX_DOCUMENT", documentId, "CREATE", null, invoiceNumber);
    return find(documentId).orElseThrow();
  }

  @Transactional
  public TaxDto.DocumentResponse revise(Long id, TaxDto.RevisionRequest request) {
    Long org = org();
    Record doc =
        dsl.select(
                field("store_id", Long.class),
                field("place_of_supply_state", String.class),
                field("version", Long.class),
                field("status", String.class))
            .from(table("tax_documents"))
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(id))
            .fetchOne();
    if (doc == null) throw new IllegalArgumentException("Tax document not found: " + id);
    if (!"GENERATED".equals(doc.get(field("status", String.class))))
      throw new IllegalStateException("Only generated tax documents can be revised");
    Record registration =
        dsl.select(field("state_code", String.class))
            .from(table("gst_registrations"))
            .where(field("organization_id", Long.class).eq(org))
            .and(field("store_id", Long.class).eq(doc.get(field("store_id", Long.class))))
            .and(field("is_active", Boolean.class).eq(true))
            .orderBy(field("id", Long.class))
            .fetchOne();
    if (registration == null)
      throw new IllegalStateException("No active GST registration is available for this document");
    TaxDto.CalculateResponse calculation =
        taxService.calculate(
            new TaxDto.CalculateRequest(
                registration.get(field("state_code", String.class)),
                doc.get(field("place_of_supply_state", String.class)),
                false,
                request.lines().stream()
                    .map(
                        line ->
                            new TaxDto.Line(
                                line.productId(),
                                line.hsnSac(),
                                line.categoryCode(),
                                line.taxableAmount(),
                                line.gstRate(),
                                line.cessRate()))
                    .toList()));
    int updated =
        dsl.update(table("tax_documents"))
            .set(field("total_taxable_amount", BigDecimal.class), calculation.taxableAmount())
            .set(field("total_tax_amount", BigDecimal.class), calculation.totalTax())
            .set(field("version", Long.class), field("version", Long.class).add(1L))
            .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(id))
            .and(field("version", Long.class).eq(request.expectedVersion()))
            .execute();
    if (updated == 0) throw new IllegalStateException("Tax document version has changed: " + id);
    dsl.deleteFrom(table("tax_document_lines"))
        .where(field("tax_document_id", Long.class).eq(id))
        .execute();
    for (TaxDto.LineResult line : calculation.lines())
      dsl.insertInto(table("tax_document_lines"))
          .set(field("tax_document_id", Long.class), id)
          .set(field("line_no", Integer.class), calculation.lines().indexOf(line) + 1)
          .set(field("product_id", Long.class), line.productId())
          .set(field("hsn_sac", String.class), line.hsnSac())
          .set(field("tax_category_code", String.class), line.categoryCode())
          .set(field("taxable_amount", BigDecimal.class), line.taxableAmount())
          .set(field("cgst_rate", BigDecimal.class), line.cgstRate())
          .set(field("cgst_amount", BigDecimal.class), line.cgst())
          .set(field("sgst_rate", BigDecimal.class), line.sgstRate())
          .set(field("sgst_amount", BigDecimal.class), line.sgst())
          .set(field("igst_rate", BigDecimal.class), line.igstRate())
          .set(field("igst_amount", BigDecimal.class), line.igst())
          .set(field("cess_rate", BigDecimal.class), line.cessRate())
          .set(field("cess_amount", BigDecimal.class), line.cess())
          .set(field("created_at", OffsetDateTime.class), OffsetDateTime.now())
          .execute();
    event(id, "REVISED", null, null, "Tax document revised");
    return find(id).orElseThrow();
  }

  @Transactional
  public TaxDto.DocumentResponse post(Long id, Long expectedVersion) {
    Long org = org();
    updateStatus(org, id, "POSTED", expectedVersion, "POST");
    return find(id).orElseThrow();
  }

  @Transactional
  public TaxDto.DocumentResponse cancel(Long id, TaxDto.CancelRequest request) {
    Long org = org();
    updateStatus(org, id, "CANCELLED", request.expectedVersion(), "CANCEL:" + request.reason());
    return find(id).orElseThrow();
  }

  @Transactional
  public TaxDto.SubmissionResponse retry(TaxDto.SubmitRequest request) {
    return submit(request);
  }

  @Transactional
  public TaxDto.SubmissionResponse cancelSubmission(Long taxDocumentId) {
    Long org = org();
    int n =
        dsl.update(table("e_invoice_submissions"))
            .set(field("status", String.class), "CANCELLED")
            .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
            .where(field("organization_id", Long.class).eq(org))
            .and(field("tax_document_id", Long.class).eq(taxDocumentId))
            .and(field("status", String.class).in("PENDING", "RETRYABLE_FAILURE"))
            .execute();
    if (n == 0)
      throw new IllegalStateException(
          "E-invoice submission cannot be cancelled in its current state");
    event(taxDocumentId, "E_INVOICE_CANCEL_REQUESTED", null, null, "Cancelled locally");
    return submission(taxDocumentId).orElseThrow();
  }

  @Transactional
  public TaxDto.SubmissionResponse submit(TaxDto.SubmitRequest request) {
    Long org = org();
    Record doc =
        dsl.select(field("id", Long.class), field("status", String.class))
            .from(table("tax_documents"))
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(request.taxDocumentId()))
            .fetchOne();
    if (doc == null)
      throw new IllegalArgumentException("Tax document not found: " + request.taxDocumentId());
    if (!"POSTED".equals(doc.get(field("status", String.class))))
      throw new IllegalStateException("Only posted tax documents can be submitted for e-invoicing");
    Record existing =
        dsl.select()
            .from(table("e_invoice_submissions"))
            .where(field("organization_id", Long.class).eq(org))
            .and(field("tax_document_id", Long.class).eq(request.taxDocumentId()))
            .fetchOne();
    if (existing != null
        && !request.idempotencyKey().equals(existing.get(field("idempotency_key", String.class))))
      throw new IllegalStateException(
          "Tax document already has a different e-invoice submission key");
    if (existing == null)
      dsl.insertInto(table("e_invoice_submissions"))
          .set(field("organization_id", Long.class), org)
          .set(field("tax_document_id", Long.class), request.taxDocumentId())
          .set(field("idempotency_key", String.class), request.idempotencyKey())
          .set(field("status", String.class), "PENDING")
          .execute();
    EInvoiceProvider p = provider.getIfAvailable();
    if (p == null) {
      updateSubmission(
          org,
          request.taxDocumentId(),
          "RETRYABLE_FAILURE",
          null,
          null,
          null,
          "No e-invoice provider is configured",
          true);
      throw new IllegalStateException("No e-invoice provider is configured");
    }
    EInvoiceProvider.Submission result =
        p.submit(request.taxDocumentId(), request.idempotencyKey());
    updateSubmission(
        org,
        request.taxDocumentId(),
        result.status(),
        result.irn(),
        result.ackNumber(),
        result.ackAt(),
        result.errorMessage(),
        true);
    dsl.update(table("e_invoice_submissions"))
        .set(field("signed_qr", String.class), result.signedQr())
        .set(field("response_json", String.class), result.responseJson())
        .where(field("organization_id", Long.class).eq(org))
        .and(field("tax_document_id", Long.class).eq(request.taxDocumentId()))
        .execute();
    return submission(request.taxDocumentId()).orElseThrow();
  }

  @Transactional(readOnly = true)
  public Optional<TaxDto.DocumentResponse> find(Long id) {
    Long org = org();
    var status = field("status", String.class);
    var taxable = field("total_taxable_amount", BigDecimal.class);
    var tax = field("total_tax_amount", BigDecimal.class);
    var version = field("version", Long.class);
    return dsl.select(
            field("id", Long.class),
            field("sale_id", Long.class),
            field("organization_id", Long.class),
            field("store_id", Long.class),
            field("document_type", String.class),
            field("invoice_number", String.class),
            status,
            taxable,
            tax,
            field("place_of_supply_state", String.class),
            version)
        .from(table("tax_documents"))
        .where(field("organization_id", Long.class).eq(org))
        .and(field("id", Long.class).eq(id))
        .fetchOptional(
            r ->
                new TaxDto.DocumentResponse(
                    r.get(field("id", Long.class)),
                    r.get(field("sale_id", Long.class)),
                    r.get(field("organization_id", Long.class)),
                    r.get(field("store_id", Long.class)),
                    r.get(field("document_type", String.class)),
                    r.get(field("invoice_number", String.class)),
                    r.get(status),
                    r.get(taxable),
                    r.get(tax),
                    r.get(field("place_of_supply_state", String.class)),
                    r.get(version)));
  }

  @Transactional(readOnly = true)
  public Optional<TaxDto.SubmissionResponse> submission(Long taxDocumentId) {
    Long org = org();
    return dsl.select()
        .from(table("e_invoice_submissions"))
        .where(field("organization_id", Long.class).eq(org))
        .and(field("tax_document_id", Long.class).eq(taxDocumentId))
        .fetchOptional(
            r ->
                new TaxDto.SubmissionResponse(
                    r.get(field("id", Long.class)),
                    taxDocumentId,
                    r.get(field("status", String.class)),
                    r.get(field("irn", String.class)),
                    r.get(field("ack_number", String.class)),
                    r.get(field("signed_qr", String.class)),
                    r.get(field("error_message", String.class)),
                    r.get(field("attempt_count", Integer.class))));
  }

  private void updateStatus(Long org, Long id, String status, Long expectedVersion, String event) {
    int n =
        dsl.update(table("tax_documents"))
            .set(field("status", String.class), status)
            .set(field("version", Long.class), field("version", Long.class).add(1L))
            .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(id))
            .and(field("version", Long.class).eq(expectedVersion))
            .execute();
    if (n == 0)
      throw new IllegalStateException("Tax document was not found or version has changed: " + id);
    event(id, event, null, null, event);
  }

  private void event(Long documentId, String type, String code, String message, String response) {
    dsl.insertInto(table("tax_document_events"))
        .set(field("tax_document_id", Long.class), documentId)
        .set(field("event_type", String.class), type)
        .set(field("response_code", String.class), code)
        .set(field("response_message", String.class), message == null ? response : message)
        .set(field("response_json", String.class), response)
        .execute();
  }

  private String nextInvoiceNumber(Long org, Long storeId, Long registerId, LocalDate date) {
    String fy =
        date.getMonthValue() >= 4
            ? date.getYear() + "-" + (date.getYear() + 1)
            : (date.getYear() - 1) + "-" + date.getYear();
    Record r =
        dsl.fetchOne(
            "INSERT INTO invoice_number_sequences (organization_id, store_id, register_id,"
                + " financial_year, next_sequence) VALUES (?, ?, ?, ?, 2) ON CONFLICT"
                + " (organization_id, store_id, register_id, financial_year) DO UPDATE SET"
                + " next_sequence = invoice_number_sequences.next_sequence + 1 RETURNING"
                + " next_sequence - 1 AS allocated",
            org,
            storeId,
            registerId,
            fy);
    Long n = r == null ? null : r.get(field("allocated", Long.class));
    if (n == null) throw new IllegalStateException("Invoice number was not allocated");
    return "INV/" + fy + "/" + storeId + "/" + registerId + "/" + String.format("%06d", n);
  }

  private void updateSubmission(
      Long org,
      Long doc,
      String status,
      String irn,
      String ack,
      OffsetDateTime ackAt,
      String error,
      boolean increment) {
    var update =
        dsl.update(table("e_invoice_submissions"))
            .set(field("status", String.class), status)
            .set(field("irn", String.class), irn)
            .set(field("ack_number", String.class), ack)
            .set(field("ack_at", OffsetDateTime.class), ackAt)
            .set(field("error_message", String.class), error)
            .set(field("last_attempt_at", OffsetDateTime.class), OffsetDateTime.now());
    if (increment)
      update =
          update.set(
              field("attempt_count", Integer.class), field("attempt_count", Integer.class).add(1));
    update
        .where(field("organization_id", Long.class).eq(org))
        .and(field("tax_document_id", Long.class).eq(doc))
        .execute();
  }

  private Long org() {
    return CurrentUserContext.getCurrentOrganizationId()
        .orElseThrow(MissingOrganizationContextException::new);
  }

  private Long user() {
    return CurrentUserContext.getCurrentUserId().orElse(null);
  }
}
