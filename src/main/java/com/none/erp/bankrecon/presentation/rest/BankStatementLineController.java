package com.none.erp.bankrecon.presentation.rest;

import com.none.erp.bankrecon.application.dto.BankReconDto;
import com.none.erp.bankrecon.application.service.BankStatementLineService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Statement line endpoints: manual match/unmatch, ignore/unignore and posting
 * of unmatched charge/interest lines to the ledger.
 */
@RestController
@RequestMapping("/api/v1/bankrecon/lines")
@Tag(name = "Bank Statement Lines", description = "Match, ignore and post individual bank statement lines")
public class BankStatementLineController {

    private final BankStatementLineService lineService;

    public BankStatementLineController(BankStatementLineService lineService) {
        this.lineService = lineService;
    }

    @PostMapping("/{lineId}/match")
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public BankReconDto.LineResponse match(@PathVariable Long lineId,
                                           @Valid @RequestBody BankReconDto.MatchRequest request) {
        return lineService.match(lineId, request);
    }

    @PostMapping("/{lineId}/unmatch")
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public BankReconDto.LineResponse unmatch(@PathVariable Long lineId,
                                             @Valid @RequestBody BankReconDto.LineActionRequest request) {
        return lineService.unmatch(lineId, request.expectedVersion());
    }

    @PostMapping("/{lineId}/ignore")
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public BankReconDto.LineResponse ignore(@PathVariable Long lineId,
                                            @Valid @RequestBody BankReconDto.LineActionRequest request) {
        return lineService.ignore(lineId, request.expectedVersion());
    }

    @PostMapping("/{lineId}/unignore")
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public BankReconDto.LineResponse unignore(@PathVariable Long lineId,
                                              @Valid @RequestBody BankReconDto.LineActionRequest request) {
        return lineService.unignore(lineId, request.expectedVersion());
    }

    @PostMapping("/{lineId}/post")
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public BankReconDto.LineResponse post(@PathVariable Long lineId,
                                          @Valid @RequestBody BankReconDto.PostRequest request) {
        return lineService.post(lineId, request);
    }
}
