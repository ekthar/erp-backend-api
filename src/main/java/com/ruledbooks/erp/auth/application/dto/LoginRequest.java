package com.ruledbooks.erp.auth.application.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "User Name is required")
        String username,

        @NotBlank(message = "Password is required")
        String password) {
}
