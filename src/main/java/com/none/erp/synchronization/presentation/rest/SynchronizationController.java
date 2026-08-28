package com.none.erp.synchronization.presentation.rest;

import com.none.erp.synchronization.application.dto.SynchronizationDto;
import com.none.erp.synchronization.application.service.SynchronizationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/synchronization")
public class SynchronizationController {
    private final SynchronizationService service;

    public SynchronizationController(SynchronizationService service) { this.service = service; }

    @PostMapping("/devices")
    @PreAuthorize("hasAuthority('sync:manage')")
    public SynchronizationDto.DeviceResponse registerDevice(@Valid @RequestBody SynchronizationDto.RegisterDeviceRequest request) {
        return service.registerDevice(request);
    }

    @PostMapping("/transactions")
    @PreAuthorize("hasAuthority('sync:write')")
    public SynchronizationDto.UploadResponse upload(@Valid @RequestBody SynchronizationDto.UploadTransactionRequest request) {
        return service.upload(request);
    }

    @GetMapping("/devices/{deviceId}/transactions")
    @PreAuthorize("hasAuthority('sync:read')")
    public SynchronizationDto.DownloadResponse download(@PathVariable Long deviceId,
                                                         @RequestParam(defaultValue = "0") long afterSequence) {
        return service.download(deviceId, afterSequence);
    }

    @GetMapping("/transactions/{id}")
    @PreAuthorize("hasAuthority('sync:read')")
    public SynchronizationDto.TransactionStatus status(@PathVariable Long id) {
        return service.status(id);
    }

    @PostMapping("/checkpoints/{deviceId}")
    @PreAuthorize("hasAuthority('sync:write')")
    public SynchronizationDto.CheckpointResponse checkpoint(@PathVariable Long deviceId, @RequestParam long lastUploadedSequence) {
        return service.checkpoint(deviceId, lastUploadedSequence);
    }

    @GetMapping("/health")
    @PreAuthorize("hasAuthority('sync:read')")
    public SynchronizationDto.SyncHealthResponse health() { return service.health(); }

    @GetMapping("/conflicts")
    @PreAuthorize("hasAuthority('sync:read')")
    public List<SynchronizationDto.ConflictResponse> conflicts() { return service.conflicts(); }

    @PatchMapping("/conflicts/{id}")
    @PreAuthorize("hasAuthority('sync:manage')")
    public SynchronizationDto.ConflictResponse resolve(@PathVariable Long id,
                                                        @Valid @RequestBody SynchronizationDto.ResolveConflictRequest request) {
        return service.resolve(id, request);
    }
}
