package com.none.erp.party.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class PartyDto {

    private PartyDto() {
    }

    public record CreatePartyRequest(
            @NotBlank @Size(max = 20) @Pattern(regexp = "^[A-Z_]+$",
                    message = "Party type must be uppercase") String partyType,
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String legalName,
            @NotBlank @Size(max = 200) String displayName,
            @Size(max = 30) String taxNumber,
            @Size(max = 30) String phone,
            @Email @Size(max = 150) String email) {
    }

    public record UpdatePartyRequest(
            @NotBlank @Size(max = 200) String legalName,
            @NotBlank @Size(max = 200) String displayName,
            @Size(max = 30) String taxNumber,
            @Size(max = 30) String phone,
            @Email @Size(max = 150) String email,
            @NotNull Boolean active) {
    }

    public record PartyResponse(
            Long id,
            Long organizationId,
            String partyType,
            String code,
            String legalName,
            String displayName,
            String taxNumber,
            String phone,
            String email,
            Boolean active,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
    }
}
