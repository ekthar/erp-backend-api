package com.ruledbooks.erp.transfer.presentation.rest;

import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.transfer.application.dto.StockTransferDto;
import com.ruledbooks.erp.transfer.application.service.StockTransferService;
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
@RequestMapping("/api/v1/stock-transfers")
@Tag(name = "Stock Transfers", description = "Draft, shipping, and receiving inventory transfer endpoints")
public class StockTransferController {

    private final StockTransferService transferService;

    public StockTransferController(StockTransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('stock-transfers:create')")
    public ResponseEntity<StockTransferDto.Response> create(
            @Valid @RequestBody StockTransferDto.CreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(transferService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('stock-transfers:read')")
    public ResponseEntity<StockTransferDto.Response> getById(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('stock-transfers:access')")
    public ResponseEntity<PageResponse<StockTransferDto.Response>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(transferService.list(page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('stock-transfers:update')")
    public ResponseEntity<StockTransferDto.Response> update(
            @PathVariable Long id,
            @Valid @RequestBody StockTransferDto.UpdateRequest request
    ) {
        return ResponseEntity.ok(transferService.update(id, request));
    }

    @PostMapping("/{id}/ship")
    @PreAuthorize("hasAuthority('stock-transfers:ship')")
    public ResponseEntity<StockTransferDto.Response> ship(
            @PathVariable Long id,
            @Valid @RequestBody StockTransferDto.LifecycleRequest request
    ) {
        return ResponseEntity.ok(transferService.ship(id, request));
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAuthority('stock-transfers:receive')")
    public ResponseEntity<StockTransferDto.Response> receive(
            @PathVariable Long id,
            @Valid @RequestBody StockTransferDto.LifecycleRequest request
    ) {
        return ResponseEntity.ok(transferService.receive(id, request));
    }
}
