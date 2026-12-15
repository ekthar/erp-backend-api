package com.none.erp.party.presentation.rest;

import com.none.erp.party.application.dto.PartyDto;
import com.none.erp.party.application.service.PartyService;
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
@RequestMapping("/api/v1/parties")
@Tag(name = "Parties", description = "Shared party master data across customers, suppliers, and other party types")
public class PartyController {

    private final PartyService service;

    public PartyController(PartyService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('parties:create')")
    public ResponseEntity<PartyDto.PartyResponse> create(
            @Valid @RequestBody PartyDto.CreatePartyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('parties:access')")
    public ResponseEntity<PageResponse<PartyDto.PartyResponse>> list(
            @RequestParam(required = false) String partyType,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(partyType, search, active, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('parties:read')")
    public ResponseEntity<PartyDto.PartyResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('parties:update')")
    public ResponseEntity<PartyDto.PartyResponse> update(
            @PathVariable Long id, @Valid @RequestBody PartyDto.UpdatePartyRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('parties:activate')")
    public ResponseEntity<PartyDto.PartyResponse> activate(@PathVariable Long id) {
        return ResponseEntity.ok(service.changeStatus(id, true));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('parties:deactivate')")
    public ResponseEntity<PartyDto.PartyResponse> deactivate(@PathVariable Long id) {
        return ResponseEntity.ok(service.changeStatus(id, false));
    }
}
