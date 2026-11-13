package com.none.erp.reporting.presentation.rest;

import com.none.erp.reporting.application.dto.ReportingDto;
import com.none.erp.reporting.application.service.DashboardOverviewService;
import com.none.erp.reporting.application.service.ReportingService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportingController {
    private final ReportingService service;
    private final DashboardOverviewService dashboardOverviewService;

    public ReportingController(ReportingService service, DashboardOverviewService dashboardOverviewService) {
        this.service = service;
        this.dashboardOverviewService = dashboardOverviewService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('reports:read')")
    public ResponseEntity<ReportingDto.DashboardResponse> dashboard(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(service.dashboard(from, to));
    }

    @GetMapping("/dashboard-overview")
    @PreAuthorize("hasAuthority('reports:read')")
    public ResponseEntity<ReportingDto.DashboardOverviewResponse> dashboardOverview(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(dashboardOverviewService.overview(from, to));
    }
}
