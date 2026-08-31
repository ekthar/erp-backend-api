package com.none.erp.synchronization.domain.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for queued offline synchronization transactions (sync_transactions). Shared by
 * the upload/download service and the background processor that claims and settles rows.
 */
public interface SyncTransactionRepository {

    Optional<TransactionRow> findById(Long transactionId);

    Optional<TransactionRow> findByIdAndOrganizationId(Long transactionId, Long organizationId);

    Optional<TransactionRow> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey);

    Optional<TransactionRow> findByDeviceAndClientSequence(Long organizationId, Long deviceId, Long clientSequence);

    List<TransactionRow> findByDeviceAfterSequence(Long organizationId, Long deviceId, long afterSequence, int limit);

    /**
     * Queues a new transaction. Falls back to a lookup by organization and idempotency key when the
     * insert's RETURNING clause is unavailable; empty when no row could be confirmed.
     */
    Optional<TransactionRow> insert(Long organizationId, Long deviceId, Long clientSequence,
                                    String idempotencyKey, String requestHash, String transactionType,
                                    String payloadJson);

    /** Updates only the state of a row, leaving every other column untouched. */
    void updateState(Long transactionId, String state);

    /** Updates the state and error code of a row. */
    void updateStateAndErrorCode(Long transactionId, String state, String errorCode);

    /** Settles a processed row with its terminal state, response payload, and error information. */
    void settle(Long transactionId, String state, String responseJson, String errorCode, OffsetDateTime processedAt);

    /**
     * Claims due rows for processing using FOR UPDATE SKIP LOCKED and marks them as processing,
     * returning the claimed ids.
     */
    List<Long> claimDueTransactions(List<String> claimableStates, String processingState, int limit);

    OffsetDateTime findOldestCreatedAtByState(Long organizationId, String state);

    long countByOrganizationIdAndState(Long organizationId, String state);

    /** Projection of a sync_transactions row consumed by the synchronization flows. */
    record TransactionRow(Long id, Long organizationId, Long deviceId, Long clientSequence,
                          String transactionType, String state, String idempotencyKey, String requestHash,
                          String payloadJson, String responseJson, String errorCode,
                          OffsetDateTime processedAt) { }
}
