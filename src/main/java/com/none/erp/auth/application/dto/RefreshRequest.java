package com.none.erp.auth.application.dto;

/**
 * Refresh request body. {@code deviceName} is optional: when the client supplies it, it is
 * recorded on the refresh session row (see {@code user_refresh_tokens.device_name}) and shown
 * in the session-management list; when omitted the row keeps its previous label and the UI
 * falls back to {@code device_info} (User-Agent).
 */
public record RefreshRequest(String refreshToken, String deviceName) {
}
