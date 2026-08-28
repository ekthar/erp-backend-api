package com.none.erp.auth.application.dto;

import com.none.erp.auth.domain.model.TwoFactorSettings.DeliveryChannel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Request/response payloads for the two-factor authentication lifecycle endpoints.
 */
public final class TwoFactorDto {

    private TwoFactorDto() {
    }

    public record EnableTwoFactorRequest(
            @NotNull DeliveryChannel channel
    ) {
    }

    public record AdminSetTwoFactorRequest(
            boolean enabled
    ) {
    }

    public record VerifyTwoFactorRequest(
            @NotBlank String challengeRef,
            @NotBlank String code
    ) {
    }

    public record TwoFactorStatusResponse(
            boolean enabled,
            String deliveryChannel
    ) {
    }
}
