package com.none.erp.pricing.rules.domain.repository;

import com.none.erp.pricing.rules.domain.model.RuleDefinition;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for pricing rules. All reads/writes are organization-scoped;
 * a null organization id (super administrator effective scope) leaves queries
 * unscoped, mirroring {@code JooqConditions.organizationScope}.
 */
public interface PricingRuleRepository {

    RuleDefinition create(RuleDefinition rule);

    Optional<RuleDefinition> findById(Long organizationId, Long id);

    /** Paged listing ordered by priority (lower first), then id. */
    List<RuleDefinition> findAll(Long organizationId, int limit, int offset);

    long count(Long organizationId);

    /**
     * Full update guarded by the expected version; returns empty when the row
     * was concurrently modified (optimistic lock) or no longer exists.
     */
    Optional<RuleDefinition> update(RuleDefinition rule, Long expectedVersion);

    /**
     * Status-only transition (activate/deactivate) guarded by the expected
     * version; null expectedVersion skips the version check.
     */
    Optional<RuleDefinition> updateStatus(Long organizationId, Long id, String status, Long expectedVersion);

    /**
     * Sets a rule's priority (position in a reorder) and bumps its version.
     * Returns the number of rows updated: 0 means "not found" or, when
     * {@code expectedVersion} is supplied, a version mismatch.
     */
    int updatePriority(Long organizationId, Long id, int priority, Long expectedVersion);

    boolean delete(Long organizationId, Long id);

    /**
     * Rules eligible for evaluation at {@code at}: ACTIVE status with an
     * inclusive validity window, ordered by priority (lower first), then id.
     */
    List<RuleDefinition> findCandidates(Long organizationId, OffsetDateTime at);

    /** Rules by explicit id (any status), ordered by priority (lower first), then id. */
    List<RuleDefinition> findByIds(Long organizationId, List<Long> ids);
}
