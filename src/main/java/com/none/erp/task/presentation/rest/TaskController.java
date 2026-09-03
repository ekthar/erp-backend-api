package com.none.erp.task.presentation.rest;

import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.task.application.dto.TaskDto;
import com.none.erp.task.application.service.TaskService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tasks")
@Tag(name = "Tasks", description = "Actionable tasks captured from domain events")
public class TaskController {

    private final TaskService service;

    public TaskController(TaskService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('tasks:access')")
    public ResponseEntity<PageResponse<TaskDto.TaskResponse>> list(
            @RequestParam(required = false) Long assigneeUserId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(assigneeUserId, status, page, size));
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('tasks:access')")
    public ResponseEntity<TaskDto.TaskSummaryResponse> summary() {
        return ResponseEntity.ok(service.summary());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('tasks:read')")
    public ResponseEntity<TaskDto.TaskResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAuthority('tasks:complete')")
    public ResponseEntity<TaskDto.TaskResponse> complete(@PathVariable Long id) {
        return ResponseEntity.ok(service.complete(id));
    }
}
