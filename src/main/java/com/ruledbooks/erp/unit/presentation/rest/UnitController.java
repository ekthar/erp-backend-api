package com.ruledbooks.erp.unit.presentation.rest;

import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.unit.application.dto.UnitDto.CreateUnitRequest;
import com.ruledbooks.erp.unit.application.dto.UnitDto.UnitResponse;
import com.ruledbooks.erp.unit.application.dto.UnitDto.UpdateUnitRequest;
import com.ruledbooks.erp.unit.application.service.UnitService;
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
@RequestMapping("/api/v1/units")
@Tag(name = "Units", description = "Endpoints for managing organization units")
public class UnitController {

    private final UnitService unitService;

    public UnitController(UnitService unitService) {
        this.unitService = unitService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('units:create')")
    public ResponseEntity<UnitResponse> create(@Valid @RequestBody CreateUnitRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(unitService.createUnit(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('units:read')")
    public ResponseEntity<UnitResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(unitService.getUnitById(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('units:access')")
    public ResponseEntity<PageResponse<UnitResponse>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(unitService.getUnits(page, size, search));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('units:update')")
    public ResponseEntity<UnitResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUnitRequest request) {
        return ResponseEntity.ok(unitService.updateUnit(id, request));
    }
}
