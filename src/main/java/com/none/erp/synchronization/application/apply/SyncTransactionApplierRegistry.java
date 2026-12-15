package com.none.erp.synchronization.application.apply;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resolves the {@link SyncTransactionApplier} for a transaction type. Appliers are collected from
 * the Spring context by type, so supporting a new offline transaction type is a matter of adding one
 * applier bean — the processor and this registry never change. Duplicate types are rejected at
 * startup so a misconfiguration fails fast rather than silently picking one applier.
 */
@Component
public class SyncTransactionApplierRegistry {

    private final Map<String, SyncTransactionApplier> appliersByType;

    public SyncTransactionApplierRegistry(List<SyncTransactionApplier> appliers) {
        this.appliersByType = appliers.stream().collect(Collectors.toMap(
                applier -> normalize(applier.transactionType()),
                Function.identity(),
                (first, second) -> {
                    throw new IllegalStateException(
                            "Duplicate sync transaction applier for type " + first.transactionType());
                }));
    }

    public Optional<SyncTransactionApplier> find(String transactionType) {
        if (transactionType == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(appliersByType.get(normalize(transactionType)));
    }

    private String normalize(String type) {
        return type == null ? null : type.trim().toUpperCase();
    }
}
