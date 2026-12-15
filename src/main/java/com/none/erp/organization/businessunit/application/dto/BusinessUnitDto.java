package com.none.erp.organization.businessunit.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

public class BusinessUnitDto {

    public record CreateBusinessUnitRequest(
            @NotBlank @Size(max = 30) @Pattern(regexp = "^[A-Z0-9_-]+$",
                    message = "Code must be uppercase alphanumeric") String code,
            @NotBlank @Size(max = 150) String name,
            Long parentId
    ) {}

    public record UpdateBusinessUnitRequest(
            @NotBlank @Size(max = 150) String name,
            Long parentId,
            @NotNull Long version
    ) {}

    /** Body of the activate/deactivate endpoints; carries the expected optimistic version. */
    public record BusinessUnitStatusRequest(
            @NotNull Long version
    ) {}

    public record BusinessUnitResponse(
            Long id,
            Long organizationId,
            String code,
            String name,
            Long parentId,
            Boolean isActive,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {}

    /** Nested tree node (one nesting level: children of root units have no children). */
    public record BusinessUnitTreeNode(
            Long id,
            Long organizationId,
            String code,
            String name,
            Long parentId,
            Boolean isActive,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            List<BusinessUnitTreeNode> children
    ) {}
}
