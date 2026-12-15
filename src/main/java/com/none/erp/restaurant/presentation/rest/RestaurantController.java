package com.none.erp.restaurant.presentation.rest;

import com.none.erp.restaurant.application.dto.RestaurantDto;
import com.none.erp.restaurant.application.service.RestaurantService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/restaurant")
@Tag(name = "Restaurant", description = "Restaurant tables and dine-in orders")
public class RestaurantController {

    private final RestaurantService service;

    public RestaurantController(RestaurantService service) {
        this.service = service;
    }

    @PostMapping("/tables")
    @PreAuthorize("hasAuthority('restaurant:manage')")
    public ResponseEntity<RestaurantDto.RestaurantTableResponse> createTable(
            @Valid @RequestBody RestaurantDto.CreateRestaurantTableRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createTable(request));
    }

    @PostMapping("/orders")
    @PreAuthorize("hasAuthority('restaurant:manage')")
    public ResponseEntity<RestaurantDto.RestaurantOrderResponse> createOrder(
            @Valid @RequestBody RestaurantDto.CreateRestaurantOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createOrder(request));
    }

    @PatchMapping("/orders/{id}/status")
    @PreAuthorize("hasAuthority('restaurant:manage')")
    public ResponseEntity<RestaurantDto.RestaurantOrderResponse> setOrderStatus(
            @PathVariable Long id, @Valid @RequestBody RestaurantDto.StatusRequest request) {
        return ResponseEntity.ok(service.setOrderStatus(id, request));
    }
}
