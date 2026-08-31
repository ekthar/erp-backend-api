package com.none.erp.weighing.presentation.rest;

import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.weighing.application.dto.WeighingDto;
import com.none.erp.weighing.application.service.WeighingImportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/weighing")
@Tag(name = "Weighing", description = "Weighing machine scale data import and records")
public class WeighingController {

    private final WeighingImportService importService;

    public WeighingController(WeighingImportService importService) {
        this.importService = importService;
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('weighing:import')")
    public ResponseEntity<WeighingDto.ImportResponse> importCsv(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(importService.importCsv(file));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('weighing:read')")
    public ResponseEntity<PageResponse<WeighingDto.WeighingRecordResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(importService.list(page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('weighing:read')")
    public ResponseEntity<WeighingDto.WeighingRecordResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(importService.get(id));
    }
}
