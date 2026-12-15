package com.none.erp.pricing.presentation.rest;

import com.none.erp.pricing.application.dto.PromotionDto;
import com.none.erp.pricing.application.service.PromotionService;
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
@RequestMapping("/api/v1/promotions")
@Tag(name = "Promotions", description = "Promotion rules, rewards, priority, exclusivity, and validity")
public class PromotionController {

    private final PromotionService service;

    public PromotionController(PromotionService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('promotions:create')")
    public ResponseEntity<PromotionDto.PromotionResponse> create(
            @Valid @RequestBody PromotionDto.CreatePromotionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('promotions:access')")
    public ResponseEntity<PageResponse<PromotionDto.PromotionResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('promotions:read')")
    public ResponseEntity<PromotionDto.PromotionResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('promotions:update')")
    public ResponseEntity<PromotionDto.PromotionResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody PromotionDto.UpdatePromotionRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }
}
