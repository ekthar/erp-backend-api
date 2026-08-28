package com.none.erp.synchronization.application.apply;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SyncTransactionApplierRegistryTest {

    private final SyncTransactionApplier inventory = applier("INVENTORY_ADJUSTMENT");
    private final SyncTransactionApplier sale = applier("SALE");

    @Test
    void resolvesApplierByTypeCaseInsensitively() {
        SyncTransactionApplierRegistry registry = new SyncTransactionApplierRegistry(List.of(inventory, sale));

        assertThat(registry.find("INVENTORY_ADJUSTMENT")).containsSame(inventory);
        assertThat(registry.find("inventory_adjustment")).containsSame(inventory);
        assertThat(registry.find(" Sale ")).containsSame(sale);
    }

    @Test
    void returnsEmptyForUnknownOrNullType() {
        SyncTransactionApplierRegistry registry = new SyncTransactionApplierRegistry(List.of(inventory));
        assertThat(registry.find("UNKNOWN")).isEmpty();
        assertThat(registry.find(null)).isEmpty();
    }

    @Test
    void rejectsDuplicateTypesAtStartup() {
        assertThatThrownBy(() -> new SyncTransactionApplierRegistry(List.of(inventory, applier("INVENTORY_ADJUSTMENT"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Duplicate sync transaction applier");
    }

    private SyncTransactionApplier applier(String type) {
        return new SyncTransactionApplier() {
            @Override
            public String transactionType() {
                return type;
            }

            @Override
            public SyncApplyResult apply(Long organizationId, String idempotencyKey, Map<String, Object> payload) {
                return SyncApplyResult.applied(Map.of());
            }
        };
    }
}
