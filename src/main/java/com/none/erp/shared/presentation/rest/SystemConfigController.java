package com.none.erp.shared.presentation.rest;

import com.none.erp.shared.application.service.SystemConfigService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/system-configs")
@Tag(name = "System Configs", description = "Database-driven system configuration values")
public class SystemConfigController {

    private final SystemConfigService service;

    public SystemConfigController(SystemConfigService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('system-configs:access')")
    public ResponseEntity<Map<String, String>> all() {
        return ResponseEntity.ok(service.all());
    }

    @PutMapping("/{key}")
    @PreAuthorize("hasAuthority('system-configs:manage')")
    public ResponseEntity<Map<String, String>> update(
            @PathVariable String key,
            @RequestBody UpdateConfigRequest request) {
        service.update(key, request.value());
        return ResponseEntity.ok(Map.of(key, service.getString(key, "")));
    }

    public record UpdateConfigRequest(@NotBlank String value) {
    }
}
