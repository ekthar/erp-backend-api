package com.none.erp.auth.domain.model;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Per-user two-factor authentication configuration. Mutable aggregate guarded by an
 * optimistic-locking {@code version}. Delivery channel selects how the one-time code is
 * sent (email or SMS). Behaviour methods keep state transitions in the domain.
 */
public class TwoFactorSettings {

    public enum DeliveryChannel {
        EMAIL,
        SMS
    }

    private final Long id;
    private final Long userId;
    private final Long organizationId;
    private boolean enabled;
    private DeliveryChannel deliveryChannel;
    private final OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private long version;

    public TwoFactorSettings(Long id,
                             Long userId,
                             Long organizationId,
                             boolean enabled,
                             DeliveryChannel deliveryChannel,
                             OffsetDateTime createdAt,
                             OffsetDateTime updatedAt,
                             long version) {
        this.id = id;
        this.userId = userId;
        this.organizationId = organizationId;
        this.enabled = enabled;
        this.deliveryChannel = deliveryChannel;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    /**
     * Creates a fresh, disabled settings record for a user defaulting to email delivery.
     */
    public static TwoFactorSettings createNew(Long userId, Long organizationId) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new TwoFactorSettings(null, userId, organizationId, false,
                DeliveryChannel.EMAIL, now, now, 0L);
    }

    /** Enables two-factor authentication with the given delivery channel. */
    public void enable(DeliveryChannel channel) {
        this.enabled = true;
        this.deliveryChannel = channel == null ? DeliveryChannel.EMAIL : channel;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Disables two-factor authentication, retaining the previously chosen channel. */
    public void disable() {
        this.enabled = false;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getOrganizationId() { return organizationId; }
    public boolean isEnabled() { return enabled; }
    public DeliveryChannel getDeliveryChannel() { return deliveryChannel; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
