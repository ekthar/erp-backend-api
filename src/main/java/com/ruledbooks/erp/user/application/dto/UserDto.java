package com.ruledbooks.erp.user.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public class UserDto {

    public record CreateUserRequest(
            @NotBlank @Size(max = 80) String username,
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 30) String phoneNumber,
            @NotBlank @Size(min = 6) String password,
            @NotBlank @Size(max = 120) String displayName
    ) {}

    public record UpdateUserRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 30) String phoneNumber,
            @NotBlank @Size(max = 120) String displayName,
            Boolean isActive
    ) {}

    public record ChangePasswordRequest(
            @NotBlank String oldPassword,
            @NotBlank @Size(min = 6) String newPassword
    ) {}

    public record UserResponse(
            Long id,
            Long organizationId,
            String username,
            String email,
            String phoneNumber,
            String displayName,
            Boolean isActive,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {}
}