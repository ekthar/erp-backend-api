package com.none.erp.servicejob.presentation.rest;

import com.none.erp.servicejob.application.dto.ServiceJobDto;
import com.none.erp.servicejob.application.service.ServiceJobService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/service-jobs")
@Tag(name = "Service Jobs", description = "Repair and service job management")
public class ServiceJobController {

    private final ServiceJobService service;

    public ServiceJobController(ServiceJobService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('service-jobs:manage')")
    public ResponseEntity<ServiceJobDto.ServiceJobResponse> create(@Valid @RequestBody ServiceJobDto.CreateServiceJobRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createJob(request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('service-jobs:manage')")
    public ResponseEntity<ServiceJobDto.ServiceJobResponse> setStatus(
            @PathVariable Long id, @Valid @RequestBody ServiceJobDto.StatusRequest request) {
        return ResponseEntity.ok(service.setJobStatus(id, request));
    }
}
