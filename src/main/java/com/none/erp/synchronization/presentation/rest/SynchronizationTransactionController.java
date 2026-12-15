package com.none.erp.synchronization.presentation.rest;

import com.none.erp.synchronization.application.dto.SynchronizationDto;
import com.none.erp.synchronization.application.service.SynchronizationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/synchronization")
@Tag(name = "Synchronization Transactions", description = "Offline transaction upload, download, and checkpoints")
public class SynchronizationTransactionController {

    private final SynchronizationService service;

    public SynchronizationTransactionController(SynchronizationService service) {
        this.service = service;
    }

    @PostMapping("/transactions")
    @PreAuthorize("hasAuthority('sync:write')")
    public ResponseEntity<SynchronizationDto.UploadResponse> upload(@Valid @RequestBody SynchronizationDto.UploadTransactionRequest request) {
        return ResponseEntity.ok(service.upload(request));
    }

    @GetMapping("/devices/{deviceId}/transactions")
    @PreAuthorize("hasAuthority('sync:read')")
    public ResponseEntity<SynchronizationDto.DownloadResponse> download(@PathVariable Long deviceId,
                                                         @RequestParam(defaultValue = "0") long afterSequence) {
        return ResponseEntity.ok(service.download(deviceId, afterSequence));
    }

    @GetMapping("/transactions/{id}")
    @PreAuthorize("hasAuthority('sync:read')")
    public ResponseEntity<SynchronizationDto.TransactionStatus> status(@PathVariable Long id) {
        return ResponseEntity.ok(service.status(id));
    }

    @PostMapping("/checkpoints/{deviceId}")
    @PreAuthorize("hasAuthority('sync:write')")
    public ResponseEntity<SynchronizationDto.CheckpointResponse> checkpoint(@PathVariable Long deviceId, @RequestParam long lastUploadedSequence) {
        return ResponseEntity.ok(service.checkpoint(deviceId, lastUploadedSequence));
    }
}
