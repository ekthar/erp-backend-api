package com.none.erp.synchronization.application.apply;

import java.util.Map;

/**
 * Applies one type of queued offline transaction to the operational domain. Each applier owns a
 * single {@code transactionType} and translates the uploaded payload into a call on its module's
 * own service or contract — it never writes another module's tables directly. New offline
 * transaction types are supported by adding an applier bean; the processor discovers them by type
 * and needs no change. This mirrors the report engine's provider-registry extensibility.
 *
 * <p>Implementations must be idempotent: the processor may re-present the same transaction after a
 * crash, and the underlying domain services already key their writes on idempotency keys, so an
 * applier should derive a stable key from the transaction (e.g. its idempotency key) and pass it
 * through.
 */
public interface SyncTransactionApplier {

    /** The uppercase transaction type this applier handles (e.g. {@code INVENTORY_ADJUSTMENT}). */
    String transactionType();

    /**
     * Applies the payload for a transaction belonging to {@code organizationId}. The
     * {@code idempotencyKey} is the queued transaction's key and should be used to make the
     * underlying domain write idempotent.
     */
    SyncApplyResult apply(Long organizationId, String idempotencyKey, Map<String, Object> payload);
}
