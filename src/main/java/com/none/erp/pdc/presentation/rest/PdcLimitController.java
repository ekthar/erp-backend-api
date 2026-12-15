package com.none.erp.pdc.presentation.rest;

import com.none.erp.pdc.application.dto.PdcDto;
import com.none.erp.pdc.application.service.PdcService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Per-day cheque payment limits: each date carries its own customizable cap. */
@RestController
@RequestMapping("/api/v1/pdc")
@Tag(name = "PDC Day Limits", description = "Per-day caps on total cheque payment amounts")
public class PdcLimitController {

    private final PdcService pdcService;

    public PdcLimitController(PdcService pdcService) {
        this.pdcService = pdcService;
    }

    @PostMapping("/limits")
    @PreAuthorize("hasAuthority('pdc:manage')")
    public ResponseEntity<PdcDto.LimitResponse> upsert(
            @Valid @RequestBody PdcDto.LimitRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pdcService.upsertLimit(request));
    }

    @GetMapping("/limits")
    @PreAuthorize("hasAuthority('pdc:read')")
    public List<PdcDto.LimitResponse> list(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return pdcService.listLimits(from, to);
    }
}
