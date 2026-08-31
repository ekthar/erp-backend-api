package com.none.erp.customer.presentation.rest;

import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.application.service.CustomerGroupService;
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
@RequestMapping("/api/v1/customers/groups")
@Tag(name = "Customer Groups", description = "Customer group, pricing, and discount management")
public class CustomerGroupController {

    private final CustomerGroupService service;

    public CustomerGroupController(CustomerGroupService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('customer-groups:create')")
    public ResponseEntity<CustomerDto.GroupResponse> create(
            @Valid @RequestBody CustomerDto.CreateGroupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createGroup(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('customer-groups:access')")
    public PageResponse<CustomerDto.GroupResponse> list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listGroups(page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('customer-groups:read')")
    public CustomerDto.GroupResponse get(@PathVariable Long id) {
        return service.getGroup(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('customer-groups:update')")
    public CustomerDto.GroupResponse update(
            @PathVariable Long id, @Valid @RequestBody CustomerDto.UpdateGroupRequest request) {
        return service.updateGroup(id, request);
    }
}
