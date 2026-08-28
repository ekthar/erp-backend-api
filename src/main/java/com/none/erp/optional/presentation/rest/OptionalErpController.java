package com.none.erp.optional.presentation.rest;

import com.none.erp.optional.application.dto.OptionalErpDto;
import com.none.erp.optional.application.service.OptionalErpService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/optional-erp")
@PreAuthorize("hasAuthority('optional-erp:manage')")
public class OptionalErpController {
    private final OptionalErpService service;
    public OptionalErpController(OptionalErpService service) { this.service = service; }

    @PostMapping("/service-jobs")
    @ResponseStatus(HttpStatus.CREATED)
    public OptionalErpDto.ServiceJobResponse createJob(@Valid @RequestBody OptionalErpDto.CreateServiceJobRequest request) { return service.createJob(request); }

    @PatchMapping("/service-jobs/{id}/status")
    public OptionalErpDto.ServiceJobResponse setJobStatus(@PathVariable Long id, @Valid @RequestBody OptionalErpDto.StatusRequest request) { return service.setJobStatus(id, request); }

    @PostMapping("/restaurant/tables")
    @ResponseStatus(HttpStatus.CREATED)
    public OptionalErpDto.RestaurantTableResponse createTable(@Valid @RequestBody OptionalErpDto.CreateRestaurantTableRequest request) { return service.createTable(request); }

    @PostMapping("/restaurant/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OptionalErpDto.RestaurantOrderResponse createOrder(@Valid @RequestBody OptionalErpDto.CreateRestaurantOrderRequest request) { return service.createOrder(request); }

    @PatchMapping("/restaurant/orders/{id}/status")
    public OptionalErpDto.RestaurantOrderResponse setOrderStatus(@PathVariable Long id, @Valid @RequestBody OptionalErpDto.StatusRequest request) { return service.setOrderStatus(id, request); }

    @PostMapping("/attendance")
    @ResponseStatus(HttpStatus.CREATED)
    public OptionalErpDto.AttendanceResponse recordAttendance(@Valid @RequestBody OptionalErpDto.AttendanceRequest request) { return service.recordAttendance(request); }

    @PostMapping("/salary-runs")
    @ResponseStatus(HttpStatus.CREATED)
    public OptionalErpDto.SalaryRunResponse createSalaryRun(@Valid @RequestBody OptionalErpDto.SalaryRunRequest request) { return service.createSalaryRun(request); }

    @PostMapping("/salary-runs/{id}/approve")
    public OptionalErpDto.SalaryRunResponse approveSalaryRun(@PathVariable Long id) { return service.approveSalaryRun(id); }
}
