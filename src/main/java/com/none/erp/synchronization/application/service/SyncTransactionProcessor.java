package com.none.erp.synchronization.application.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.synchronization.application.apply.SyncApplyResult;
import com.none.erp.synchronization.application.apply.SyncTransactionApplier;
import com.none.erp.synchronization.application.apply.SyncTransactionApplierRegistry;
import com.none.erp.synchronization.domain.SyncTransactionState;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository.TransactionRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Applies queued offline transactions to the operational domain. Uploaded rows sit in
 * {@code sync_transactions} as PENDING until this processor claims and applies them; before it
 * existed an uploaded transaction was accepted and deduplicated but never integrated into sales or
 * inventory. Each row is dispatched to the {@link SyncTransactionApplier} registered for its type.
 *
 * <p>Claiming uses {@code FOR UPDATE SKIP LOCKED}, so multiple application instances process
 * different rows without stepping on each other — the same pattern as the outbox relay. Each
 * transaction is applied in its own {@code REQUIRES_NEW} transaction so one failure cannot roll back
 * the progress of its neighbours, and so a domain rollback leaves the row settlement intact.
 */
@Service
public class SyncTransactionProcessor {

    private static final Logger LOGGER = LoggerFactory.getLogger(SyncTransactionProcessor.class);

    private final SyncTransactionRepository transactionRepository;
    private final ObjectMapper objectMapper;
    private final SyncTransactionApplierRegistry applierRegistry;
    private final int batchSize;

    public SyncTransactionProcessor(SyncTransactionRepository transactionRepository,
                                    ObjectMapper objectMapper,
                                    SyncTransactionApplierRegistry applierRegistry,
                                    @Value("${sync.processor.batch-size:50}") int batchSize) {
        this.transactionRepository = transactionRepository;
        this.objectMapper = objectMapper;
        this.applierRegistry = applierRegistry;
        this.batchSize = batchSize;
    }

    /**
     * Claims a batch of due transactions in one transaction, then settles each independently. The
     * two boundaries are separate methods so that claiming commits before per-row application: a
     * scheduler invokes this from another bean, so the {@code @Transactional} proxies apply.
     */
    public int processBatch(SyncTransactionProcessor self) {
        List<Long> claimed = self.claim();
        int settled = 0;
        for (Long id : claimed) {
            try {
                self.applyOne(id);
                settled++;
            } catch (RuntimeException unexpected) {
                // A settlement should never throw (appliers translate failures to results), but if it
                // does, return the row to PENDING so it is retried rather than stuck in PROCESSING.
                LOGGER.warn("Unexpected error settling sync transaction {}; returning to PENDING", id, unexpected);
                self.returnToPending(id);
            }
        }
        return settled;
    }

    @Transactional
    public List<Long> claim() {
        return transactionRepository.claimDueTransactions(
                List.of(SyncTransactionState.PENDING.name(), SyncTransactionState.FAILED.name()),
                SyncTransactionState.PROCESSING.name(),
                batchSize);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void applyOne(Long id) {
        Optional<TransactionRow> row = transactionRepository.findById(id);
        if (row.isEmpty()) {
            return;
        }
        Long organizationId = row.get().organizationId();
        String type = row.get().transactionType();
        String idempotencyKey = row.get().idempotencyKey();
        Map<String, Object> payload = readPayload(row.get().payloadJson());

        Optional<SyncTransactionApplier> applier = applierRegistry.find(type);
        if (applier.isEmpty()) {
            settle(id, SyncTransactionState.FAILED, null, "NO_APPLIER");
            return;
        }

        SyncApplyResult result = applier.get().apply(organizationId, idempotencyKey, payload);
        switch (result.status()) {
            case APPLIED -> settle(id, SyncTransactionState.APPLIED, result.response(), null);
            case PERMANENT_FAILURE -> settle(id, SyncTransactionState.FAILED, null, result.errorCode());
            case RETRYABLE_FAILURE -> {
                // Leave the row available for a future sweep, recording why it did not apply this time.
                transactionRepository.updateStateAndErrorCode(id, SyncTransactionState.PENDING.name(),
                        result.errorCode());
            }
        }
    }

    private void settle(Long id, SyncTransactionState state, Map<String, Object> response, String errorCode) {
        transactionRepository.settle(id, state.name(),
                response == null ? null : writeJson(response), errorCode, OffsetDateTime.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void returnToPending(Long id) {
        transactionRepository.updateState(id, SyncTransactionState.PENDING.name());
    }

    private Map<String, Object> readPayload(String json) {
        if (json == null) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() { });
        } catch (Exception invalid) {
            return Map.of();
        }
    }

    private String writeJson(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Sync response is not serializable", e);
        }
    }
}
