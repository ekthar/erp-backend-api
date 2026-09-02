package com.none.erp.outbox.presentation.rest;

import com.none.erp.outbox.application.dto.OutboxDto;
import com.none.erp.outbox.application.service.OutboxAdminService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Administrative endpoints for the transactional outbox dead-letter queue. Both
 * endpoints require the {@code outbox:manage} authority and are tenant-scoped:
 * reads use the effective organization, the re-drive uses the authenticated
 * organization for the write.
 */
@RestController
@RequestMapping("/api/outbox")
@Validated
public class OutboxAdminController {

    private final OutboxAdminService outboxAdminService;

    public OutboxAdminController(OutboxAdminService outboxAdminService) {
        this.outboxAdminService = outboxAdminService;
    }

    @GetMapping("/dead-letter")
    @PreAuthorize("hasAuthority('outbox:manage')")
    public ResponseEntity<List<OutboxDto.DeadLetterResponse>> listDeadLettered(
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        return ResponseEntity.ok(outboxAdminService.listDeadLettered(limit));
    }

    @PostMapping("/dead-letter/{id}/requeue")
    @PreAuthorize("hasAuthority('outbox:manage')")
    public ResponseEntity<OutboxDto.RequeueResponse> requeue(@PathVariable @NotNull Long id) {
        return ResponseEntity.ok(outboxAdminService.requeue(id));
    }
}
