package com.none.erp.pricing.presentation.rest;

import com.none.erp.pricing.application.dto.PricingDto;
import com.none.erp.pricing.application.service.PricingService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/pricing")
@Tag(name = "Pricing", description = "Store price lists, quantity pricing, and centralized price calculation")
public class PricingController {
    private final PricingService service;
    public PricingController(PricingService service) { this.service = service; }

    @PostMapping("/price-lists") @PreAuthorize("hasAuthority('price-lists:create')")
    public ResponseEntity<PricingDto.PriceListResponse> create(@Valid @RequestBody PricingDto.CreatePriceListRequest request) { return ResponseEntity.status(HttpStatus.CREATED).body(service.createPriceList(request)); }
    @GetMapping("/price-lists") @PreAuthorize("hasAuthority('price-lists:access')")
    public ResponseEntity<PageResponse<PricingDto.PriceListResponse>> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) { return ResponseEntity.ok(service.listPriceLists(page, size)); }
    @GetMapping("/price-lists/{id}") @PreAuthorize("hasAuthority('price-lists:read')")
    public ResponseEntity<PricingDto.PriceListResponse> get(@PathVariable Long id) { return ResponseEntity.ok(service.getPriceList(id)); }
    @PutMapping("/price-lists/{id}") @PreAuthorize("hasAuthority('price-lists:update')")
    public ResponseEntity<PricingDto.PriceListResponse> update(@PathVariable Long id, @Valid @RequestBody PricingDto.UpdatePriceListRequest request) { return ResponseEntity.ok(service.updatePriceList(id, request)); }
    @PostMapping("/price-lists/{id}/items") @PreAuthorize("hasAuthority('price-lists:update')")
    public ResponseEntity<PricingDto.PriceItemResponse> addItem(@PathVariable Long id, @Valid @RequestBody PricingDto.AddPriceItemRequest request) { return ResponseEntity.status(HttpStatus.CREATED).body(service.addItem(id, request)); }
    @PutMapping("/price-lists/{id}/items/{itemId}") @PreAuthorize("hasAuthority('price-lists:update')")
    public ResponseEntity<PricingDto.PriceItemResponse> updateItem(@PathVariable Long id, @PathVariable Long itemId, @Valid @RequestBody PricingDto.UpdatePriceItemRequest request) { return ResponseEntity.ok(service.updateItem(id, itemId, request)); }
    @PostMapping("/calculate") @PreAuthorize("hasAuthority('pricing:calculate')")
    public ResponseEntity<PricingDto.CalculateResponse> calculate(@Valid @RequestBody PricingDto.CalculateRequest request) { return ResponseEntity.ok(service.calculate(request)); }
    @PostMapping("/resolve") @PreAuthorize("hasAuthority('pricing:calculate')")
    public ResponseEntity<PricingDto.ResolveResponse> resolve(@Valid @RequestBody PricingDto.ResolveRequest request) { return ResponseEntity.ok(service.resolve(request)); }
}
