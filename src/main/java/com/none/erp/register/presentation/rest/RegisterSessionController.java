package com.none.erp.register.presentation.rest;

import com.none.erp.register.application.dto.RegisterSessionDto.*;
import com.none.erp.register.application.service.RegisterSessionService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/register-sessions")
@Tag(name = "Register Sessions", description = "Endpoints for managing register sessions")
public class RegisterSessionController {

    private final RegisterSessionService sessionService;

    public RegisterSessionController(RegisterSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping("/open")
    @PreAuthorize("hasAuthority('register-sessions:create')")
    public ResponseEntity<RegisterSessionResponse> openSession(
            @RequestHeader("X-Store-Id") Long storeId,
            @Valid @RequestBody OpenSessionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(sessionService.openSession(request, storeId));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAuthority('register-sessions:update')")
    public ResponseEntity<RegisterSessionResponse> closeSession(
            @RequestHeader("X-Store-Id") Long storeId,
            @PathVariable Long id,
            @Valid @RequestBody CloseSessionRequest request) {
        return ResponseEntity.ok(sessionService.closeSession(id, request, storeId));
    }

    @PostMapping("/{id}/verify")
    @PreAuthorize("hasAuthority('register-sessions:verify')")
    public ResponseEntity<RegisterSessionResponse> verifyDayClose(
            @RequestHeader("X-Store-Id") Long storeId,
            @PathVariable Long id) {
        return ResponseEntity.ok(sessionService.verifyDayClose(id, storeId));
    }

    @PostMapping("/{id}/post-variance")
    @PreAuthorize("hasAuthority('register-sessions:update')")
    public ResponseEntity<RegisterSessionResponse> postVariance(
            @RequestHeader("X-Store-Id") Long storeId,
            @PathVariable Long id,
            @Valid @RequestBody PostVarianceRequest request) {
        return ResponseEntity.ok(sessionService.postVariance(id, request, storeId));
    }

    @GetMapping("/{id}/day-report")
    @PreAuthorize("hasAuthority('register-sessions:read')")
    public ResponseEntity<DayReportResponse> getDayReport(
            @RequestHeader("X-Store-Id") Long storeId,
            @PathVariable Long id) {
        return ResponseEntity.ok(sessionService.getDayReport(id, storeId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('register-sessions:read')")
    public ResponseEntity<RegisterSessionResponse> getById( @RequestHeader("X-Store-Id") Long storeId, @PathVariable Long id) {
        return ResponseEntity.ok(sessionService.getSessionById(id, storeId));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('register-sessions:read')")
    public ResponseEntity<PageResponse<RegisterSessionResponse>> getAll(
            @RequestHeader("X-Store-Id") Long storeId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(sessionService.getAllSessions(page, size, storeId, search));
    }
}