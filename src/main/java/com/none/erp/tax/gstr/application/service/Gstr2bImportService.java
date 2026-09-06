package com.none.erp.tax.gstr.application.service;

import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.tax.gstr.application.dto.GstrDto;
import com.none.erp.tax.gstr.domain.exception.GstrExceptions;
import com.none.erp.tax.gstr.domain.model.Gstr2bImport;
import com.none.erp.tax.gstr.domain.model.Gstr2bInvoice;
import com.none.erp.tax.gstr.domain.model.Gstr2bMatchStatus;
import com.none.erp.tax.gstr.domain.repository.Gstr2bRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Imports a GSTR-2B portal payload for one organization + period. Re-importing a period replaces
 * the previous import (old invoice rows are deleted with the old import row), unless the period
 * has already been reconciled, in which case the request is rejected with a 409.
 */
@Service
public class Gstr2bImportService {

    private final Gstr2bRepository gstr2bRepository;
    private final Gstr2bParser parser;
    private final AuditLogWriter auditLogWriter;

    public Gstr2bImportService(Gstr2bRepository gstr2bRepository, Gstr2bParser parser,
                               AuditLogWriter auditLogWriter) {
        this.gstr2bRepository = gstr2bRepository;
        this.parser = parser;
        this.auditLogWriter = auditLogWriter;
    }

    @Transactional
    public GstrDto.Gstr2bImportResponse importGstr2b(Long organizationId, Long userId,
                                                     int periodMonth, int periodYear, String json) {
        GstrPeriod.validate(periodMonth, periodYear);
        if (json == null || json.isBlank()) {
            throw new GstrExceptions.ValidationFailed(
                    "GSTR-2B payload is required (multipart file part 'file' or raw JSON body)");
        }

        Gstr2bParser.ParsedGstr2b parsed = parser.parse(json);

        Optional<Gstr2bImport> existing = gstr2bRepository.findImportByPeriod(organizationId, periodMonth, periodYear);
        if (existing.isPresent()) {
            if (gstr2bRepository.countReconciledInvoices(existing.get().id()) > 0) {
                throw new GstrExceptions.ImportAlreadyReconciled(periodMonth, periodYear);
            }
            gstr2bRepository.deleteImport(existing.get().id());
        }

        Gstr2bImport saved = gstr2bRepository.insertImport(new Gstr2bImport(
                null, organizationId, periodMonth, periodYear, userId, null,
                parsed.invoiceCount(), parsed.totalTaxable(), parsed.totalTax(), parsed.rawPayload()));

        List<Gstr2bInvoice> invoices = parsed.invoices().stream()
                .map(p -> new Gstr2bInvoice(null, saved.id(), p.gstin(), p.invoiceNo(), p.invoiceDate(),
                        p.taxableValue(), p.igst(), p.cgst(), p.sgst(), p.cess(),
                        p.placeOfSupply(), p.docType(), Gstr2bMatchStatus.PENDING.name(), null))
                .toList();
        gstr2bRepository.insertInvoices(saved.id(), invoices);

        auditLogWriter.write(organizationId, userId, "GSTR_2B_IMPORT", saved.id(), "CREATE", null,
                "{\"period\":\"%d-%02d\",\"invoiceCount\":%d,\"totalTax\":\"%s\"}".formatted(
                        periodYear, periodMonth, parsed.invoiceCount(), parsed.totalTax()));

        return new GstrDto.Gstr2bImportResponse(saved.id(), saved.periodMonth(), saved.periodYear(),
                saved.invoiceCount(), saved.totalTaxable(), saved.totalTax(), saved.importedAt());
    }
}
