package com.none.erp.subscription.presentation.rest;

import com.none.erp.subscription.application.dto.SubscriptionDto;
import com.none.erp.subscription.application.service.SubscriptionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/subscriptions")
@Tag(name = "Subscriptions", description = "Event subscriptions that drive task capture and notifications")
public class SubscriptionController {

    private final SubscriptionService service;

    public SubscriptionController(SubscriptionService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('subscriptions:create')")
    public ResponseEntity<SubscriptionDto.SubscriptionResponse> subscribe(
            @Valid @RequestBody SubscriptionDto.SubscribeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.subscribe(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('subscriptions:access')")
    public ResponseEntity<List<SubscriptionDto.SubscriptionResponse>> listMine() {
        return ResponseEntity.ok(service.listMine());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('subscriptions:delete')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@PathVariable Long id) {
        service.unsubscribe(id);
    }
}
