package com.none.erp.restaurant.application.service;

import com.none.erp.restaurant.application.dto.RestaurantDto;
import com.none.erp.restaurant.domain.model.RestaurantOrderStatus;
import com.none.erp.restaurant.domain.model.RestaurantTableStatus;
import com.none.erp.restaurant.domain.repository.RestaurantRepository;
import com.none.erp.restaurant.domain.repository.RestaurantRepository.RestaurantOrderRow;
import com.none.erp.restaurant.domain.repository.RestaurantRepository.RestaurantTableRow;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.domain.status.StatusTransitions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

@Service
public class RestaurantService {

    // The API gate accepts a subset of the full schema vocabulary in V509.
    private static final Set<RestaurantOrderStatus> API_ORDER_STATUSES = EnumSet.of(
            RestaurantOrderStatus.OPEN, RestaurantOrderStatus.SENT, RestaurantOrderStatus.PREPARING,
            RestaurantOrderStatus.READY, RestaurantOrderStatus.SERVED, RestaurantOrderStatus.CLOSED,
            RestaurantOrderStatus.CANCELLED);

    private final RestaurantRepository restaurantRepository;

    public RestaurantService(RestaurantRepository restaurantRepository) {
        this.restaurantRepository = restaurantRepository;
    }

    @Transactional
    public RestaurantDto.RestaurantTableResponse createTable(RestaurantDto.CreateRestaurantTableRequest request) {
        Long org = requiredOrg();
        RestaurantTableRow row = restaurantRepository
                .insertTable(org, request.storeId(), request.tableCode().trim(), request.capacity())
                .orElseThrow(() -> new IllegalStateException("Restaurant table was not created"));
        return restaurantTable(row);
    }

    @Transactional
    public RestaurantDto.RestaurantOrderResponse createOrder(RestaurantDto.CreateRestaurantOrderRequest request) {
        Long org = requiredOrg();
        String orderNo = "RO-" + restaurantRepository.nextOrderNumber();
        // Derive store_id from the table when possible — restaurant_tables is restaurant-owned.
        // Do NOT query cross-module registers/register_sessions; V509 makes those columns nullable.
        Long storeId = null;
        if (request.tableId() != null) {
            if (!restaurantRepository.tableExistsInOrganization(request.tableId(), org)) {
                throw new IllegalArgumentException("Restaurant table does not belong to the organization");
            }
            String tableStatus = restaurantRepository.findTableStatus(request.tableId(), org)
                    .orElseThrow(() -> new IllegalArgumentException("Restaurant table does not belong to the organization"));
            if (!RestaurantTableStatus.AVAILABLE.code().equals(tableStatus)) {
                throw new IllegalStateException("Restaurant table is not available: " + request.tableId());
            }
            storeId = restaurantRepository.findTableStoreId(request.tableId());
            if (storeId == null) {
                throw new IllegalArgumentException("Restaurant table has no store assigned: " + request.tableId());
            }
        }
        OffsetDateTime now = OffsetDateTime.now();
        RestaurantOrderRow row = restaurantRepository
                .insertOrder(org, storeId, request.tableId(), orderNo, request.total(), now, currentUser())
                .orElseThrow(() -> new IllegalStateException("Restaurant order was not created"));
        if (request.tableId() != null) {
            restaurantRepository.updateTableStatus(request.tableId(), org, RestaurantTableStatus.OCCUPIED.code());
        }
        return restaurantOrder(row);
    }

    @Transactional
    public RestaurantDto.RestaurantOrderResponse setOrderStatus(Long id, RestaurantDto.StatusRequest request) {
        Long org = requiredOrg();
        String normalized = request.status().trim().toUpperCase(Locale.ROOT);
        RestaurantOrderStatus orderStatus;
        try {
            orderStatus = RestaurantOrderStatus.fromCode(normalized);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid restaurant order status");
        }
        if (!API_ORDER_STATUSES.contains(orderStatus)) {
            throw new IllegalArgumentException("Invalid restaurant order status");
        }
        String currentStatus = restaurantRepository.findOrderStatus(id, org)
                .orElseThrow(() -> new IllegalArgumentException("Restaurant order was not found"));
        StatusTransitions.require(RestaurantOrderStatus.fromCode(currentStatus), orderStatus,
                () -> new IllegalStateException("Illegal restaurant order status transition from "
                        + currentStatus + " to " + normalized));
        RestaurantOrderRow row = restaurantRepository
                .updateOrderStatus(id, org, orderStatus.code(), OffsetDateTime.now())
                .orElseThrow(() -> new IllegalArgumentException("Restaurant order was not found"));
        if (orderStatus.releasesTable()) {
            restaurantRepository.updateTableStatus(row.tableId(), org, RestaurantTableStatus.AVAILABLE.code());
        }
        return restaurantOrder(row);
    }

    private Long requiredOrg() {
        Long id = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        if (id == null) {
            throw new MissingOrganizationContextException();
        }
        return id;
    }

    private Long currentUser() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private RestaurantDto.RestaurantTableResponse restaurantTable(RestaurantTableRow row) {
        return new RestaurantDto.RestaurantTableResponse(
                row.id(), row.organizationId(), row.tableCode(), row.storeId(), row.capacity(), row.status());
    }

    private RestaurantDto.RestaurantOrderResponse restaurantOrder(RestaurantOrderRow row) {
        return new RestaurantDto.RestaurantOrderResponse(
                row.id(), row.organizationId(), row.tableId(), row.orderNo(), row.status(), row.total());
    }
}
