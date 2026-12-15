package com.none.erp.auth.presentation.rest;

import com.none.erp.auth.application.dto.SessionDto;
import com.none.erp.auth.application.service.SessionService;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Self-service session management over {@code user_refresh_tokens}: a user can list their
 * active sessions (flagged with the one the current request came from), revoke a single
 * device, or revoke every other device. Gated by its own permission so regular users
 * without it keep today's behaviour.
 */
@RestController
@RequestMapping("/api/v1/sessions")
@Tag(name = "Sessions", description = "List and revoke the current user's active sessions")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PreAuthorize("hasAuthority('auth:sessions:manage')")
    @GetMapping
    public ResponseEntity<List<SessionDto.SessionView>> list() {
        Long currentSessionId = CurrentUserContext.getCurrentSessionId().orElse(null);
        return ResponseEntity.ok(sessionService.listCurrentSessions(currentSessionId));
    }

    @PreAuthorize("hasAuthority('auth:sessions:manage')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> revokeOne(@PathVariable Long id) {
        sessionService.revokeSession(id);
        return ResponseEntity.ok(Map.of("message", "Session revoked successfully"));
    }

    @PreAuthorize("hasAuthority('auth:sessions:manage')")
    @DeleteMapping
    public ResponseEntity<Map<String, String>> revokeAllOthers() {
        Long currentSessionId = CurrentUserContext.getCurrentSessionId().orElse(null);
        int revoked = sessionService.revokeAllOtherSessions(currentSessionId);
        return ResponseEntity.ok(Map.of("message", revoked + " other session(s) revoked successfully"));
    }
}
