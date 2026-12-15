package com.none.erp.pdc.presentation.rest;

import com.none.erp.pdc.application.dto.PdcDto;
import com.none.erp.pdc.application.service.PdcService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** The PDC report: searchable by bank account, filterable by status and post-date range. */
@RestController
@RequestMapping("/api/v1/pdc")
@Tag(name = "PDC Report", description = "Paged PDC report with bank, status and post-date filters")
public class PdcReportController {

    private final PdcService pdcService;

    public PdcReportController(PdcService pdcService) {
        this.pdcService = pdcService;
    }

    @GetMapping("/report")
    @PreAuthorize("hasAuthority('pdc:read')")
    public PageResponse<PdcDto.ChequeResponse> report(
            @RequestParam(required = false) Long bankAccountId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return pdcService.report(bankAccountId, status, from, to, page, size);
    }
}
