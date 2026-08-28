package com.none.erp.synchronization.job;

import com.none.erp.synchronization.application.service.SyncTransactionProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Drives {@link SyncTransactionProcessor} on a fixed delay, mirroring the outbox relay: the
 * scheduler is a thin trigger while the transactional work lives on the processor bean, so its
 * {@code @Transactional} boundaries are honoured (self-invocation would bypass them). A failed
 * cycle is logged and never propagated, so a single bad batch cannot kill the scheduler.
 */
@Component
public class SyncProcessorJob {

    private static final Logger LOGGER = LoggerFactory.getLogger(SyncProcessorJob.class);

    private final SyncTransactionProcessor processor;
    private final boolean enabled;

    public SyncProcessorJob(SyncTransactionProcessor processor,
                            @Value("${sync.processor.enabled:true}") boolean enabled) {
        this.processor = processor;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${sync.processor.fixed-delay-ms:5000}")
    public void processDueTransactions() {
        if (!enabled) {
            return;
        }
        try {
            int settled = processor.processBatch(processor);
            if (settled > 0) {
                LOGGER.debug("Applied {} queued sync transactions", settled);
            }
        } catch (RuntimeException cycleFailure) {
            LOGGER.error("Sync processing cycle failed; will retry on the next cycle", cycleFailure);
        }
    }
}
