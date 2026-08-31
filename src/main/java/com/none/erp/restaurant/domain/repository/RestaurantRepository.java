package com.none.erp.restaurant.domain.repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

public interface RestaurantRepository {

    record RestaurantTableRow(
            Long id,
            Long organizationId,
            String tableCode,
            Long storeId,
            Integer capacity,
            String status
    ) {
    }

    record RestaurantOrderRow(
            Long id,
            Long organizationId,
            Long tableId,
            String orderNo,
            String status,
            BigDecimal total
    ) {
    }

    Optional<RestaurantTableRow> insertTable(
            Long organizationId,
            Long storeId,
            String tableCode,
            Integer capacity
    );

    boolean tableExistsInOrganization(Long tableId, Long organizationId);

    Long findTableStoreId(Long tableId);

    Optional<RestaurantOrderRow> insertOrder(
            Long organizationId,
            Long storeId,
            Long tableId,
            String orderNo,
            BigDecimal total,
            OffsetDateTime openedAt,
            Long createdBy
    );

    Optional<RestaurantOrderRow> updateOrderStatus(
            Long id,
            Long organizationId,
            String status,
            OffsetDateTime updatedAt
    );

    void updateTableStatus(Long tableId, Long organizationId, String status);
}
