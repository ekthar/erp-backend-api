package com.none.erp.synchronization.presentation.rest;

import com.none.erp.synchronization.application.dto.SynchronizationDto;
import com.none.erp.synchronization.application.service.SynchronizationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/synchronization")
@Tag(name = "Synchronization Operations", description = "Device registration, health, and conflict resolution")
public class SynchronizationOperationsController {

    private final SynchronizationService service;

    public SynchronizationOperationsController(SynchronizationService service) {
        this.service = service;
    }

    @PostMapping("/devices")
    @PreAuthorize("hasAuthority('sync:manage')")
    public ResponseEntity<SynchronizationDto.DeviceResponse> registerDevice(
            @Valid @RequestBody SynchronizationDto.RegisterDeviceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registerDevice(request));
    }

    @GetMapping("/health")
    @PreAuthorize("hasAuthority('sync:read')")
    public ResponseEntity<SynchronizationDto.SyncHealthResponse> health() {
        return ResponseEntity.ok(service.health());
    }

    @GetMapping("/conflicts")
    @PreAuthorize("hasAuthority('sync:read')")
    public ResponseEntity<List<SynchronizationDto.ConflictResponse>> conflicts() {
        return ResponseEntity.ok(service.conflicts());
    }

    @PatchMapping("/conflicts/{id}")
    @PreAuthorize("hasAuthority('sync:manage')")
    public ResponseEntity<SynchronizationDto.ConflictResponse> resolve(@PathVariable Long id,
                                                        @Valid @RequestBody SynchronizationDto.ResolveConflictRequest request) {
        return ResponseEntity.ok(service.resolve(id, request));
    }
}
