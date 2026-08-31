package com.none.erp.pricing.presentation.rest;

import com.none.erp.pricing.application.dto.PricingDto;
import com.none.erp.pricing.application.service.PricingService;
import com.none.erp.shared.application.dto.PageResponse;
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
@RequestMapping("/api/v1/pricing/price-lists")
@Tag(name = "Price Lists", description = "Store price lists and quantity pricing")
public class PriceListController {

    private final PricingService service;

    public PriceListController(PricingService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('price-lists:create')")
    public ResponseEntity<PricingDto.PriceListResponse> create(
            @Valid @RequestBody PricingDto.CreatePriceListRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createPriceList(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('price-lists:access')")
    public ResponseEntity<PageResponse<PricingDto.PriceListResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listPriceLists(page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('price-lists:read')")
    public ResponseEntity<PricingDto.PriceListResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.getPriceList(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('price-lists:update')")
    public ResponseEntity<PricingDto.PriceListResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody PricingDto.UpdatePriceListRequest request) {
        return ResponseEntity.ok(service.updatePriceList(id, request));
    }

    @PostMapping("/{id}/items")
    @PreAuthorize("hasAuthority('price-lists:update')")
    public ResponseEntity<PricingDto.PriceItemResponse> addItem(
            @PathVariable Long id,
            @Valid @RequestBody PricingDto.AddPriceItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addItem(id, request));
    }

    @PutMapping("/{id}/items/{itemId}")
    @PreAuthorize("hasAuthority('price-lists:update')")
    public ResponseEntity<PricingDto.PriceItemResponse> updateItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @Valid @RequestBody PricingDto.UpdatePriceItemRequest request) {
        return ResponseEntity.ok(service.updateItem(id, itemId, request));
    }
}
