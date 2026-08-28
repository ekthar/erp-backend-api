package com.none.erp.auth.application.dto;

/**
 * Returned by login when the user has two-factor authentication enabled. It carries a
 * challenge reference and a masked delivery target so the client can prompt for the OTP, but
 * NEVER the raw code and NEVER any access/refresh tokens.
 */
public record LoginChallengeResponse(
        boolean twoFactorRequired,
        String challengeRef,
        String deliveryChannel,
        String maskedDestination
) {
    public static LoginChallengeResponse of(String challengeRef, String deliveryChannel, String maskedDestination) {
        return new LoginChallengeResponse(true, challengeRef, deliveryChannel, maskedDestination);
    }
}
