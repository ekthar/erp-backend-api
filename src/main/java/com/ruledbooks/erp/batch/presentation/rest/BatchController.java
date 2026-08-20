package com.ruledbooks.erp.batch.presentation.rest;

import com.ruledbooks.erp.batch.application.dto.BatchDto;
import com.ruledbooks.erp.batch.application.service.BatchService;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/batches")
@Tag(name = "Batches", description = "Endpoints for managing product batches")
public class BatchController {

    private final BatchService batchService;

    public BatchController(BatchService batchService) {
        this.batchService = batchService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('batches:create')")
    public ResponseEntity<BatchDto.BatchResponse> create(
            @Valid @RequestBody BatchDto.CreateBatchRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(batchService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('batches:read')")
    public ResponseEntity<BatchDto.BatchResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(batchService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('batches:update')")
    public ResponseEntity<BatchDto.BatchResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody BatchDto.UpdateBatchRequest request
    ) {
        return ResponseEntity.ok(batchService.update(id, request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('batches:access')")
    public ResponseEntity<PageResponse<BatchDto.BatchResponse>> getAll(
            @RequestParam Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(batchService.list(productId, page, size));
    }
}
