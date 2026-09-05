package com.none.erp.eventsubscription.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class EventSubscriptionDto {

    private EventSubscriptionDto() {
    }

    public record SubscribeRequest(
            @NotBlank @Size(max = 80) @Pattern(regexp = "^[A-Z_]+$",
                    message = "Event type must be uppercase") String eventType,
            @NotBlank @Pattern(regexp = "^(IN_APP|EMAIL)$",
                    message = "Channel must be IN_APP or EMAIL") String channel) {
    }

    public record SubscriptionResponse(
            Long id,
            Long organizationId,
            Long userId,
            String eventType,
            String channel,
            boolean active,
            OffsetDateTime createdAt) {
    }
}
