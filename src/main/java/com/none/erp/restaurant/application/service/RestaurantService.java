package com.none.erp.restaurant.application.service;

import com.none.erp.restaurant.application.dto.RestaurantDto;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Locale;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Service
public class RestaurantService {

    private final DSLContext dsl;

    public RestaurantService(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Transactional
    public RestaurantDto.RestaurantTableResponse createTable(RestaurantDto.CreateRestaurantTableRequest request) {
        Long org = requiredOrg();
        Record row = dsl.insertInto(table("restaurant_tables"))
                .set(field("organization_id", Long.class), org)
                .set(field("store_id", Long.class), request.storeId())
                .set(field("table_code", String.class), request.tableCode().trim())
                .set(field("capacity", Integer.class), request.capacity())
                .returning().fetchOne();
        if (row == null) {
            throw new IllegalStateException("Restaurant table was not created");
        }
        return restaurantTable(row);
    }

    @Transactional
    public RestaurantDto.RestaurantOrderResponse createOrder(RestaurantDto.CreateRestaurantOrderRequest request) {
        Long org = requiredOrg();
        if (request.tableId() != null && !dsl.fetchExists(selectOne().from(table("restaurant_tables"))
                .where(field("id", Long.class).eq(request.tableId()))
                .and(field("organization_id", Long.class).eq(org)))) {
            throw new IllegalArgumentException("Restaurant table does not belong to the organization");
        }
        String orderNo = "RO-" + System.currentTimeMillis();
        // Derive store_id from the table when possible — restaurant_tables is restaurant-owned.
        // Do NOT query cross-module registers/register_sessions; V509 makes those columns nullable.
        Long storeId = null;
        if (request.tableId() != null) {
            try {
                Record t = dsl.select(field("store_id", Long.class)).from(table("restaurant_tables"))
                        .where(field("id", Long.class).eq(request.tableId())).fetchOne();
                if (t != null) {
                    storeId = t.get("store_id", Long.class);
                }
            } catch (Exception ignored) {
                // store derivation is best-effort; the order stays store-less
            }
        }
        OffsetDateTime now = OffsetDateTime.now();
        Record row = dsl.insertInto(table("restaurant_orders"))
                .set(field("organization_id", Long.class), org)
                .set(field("store_id", Long.class), storeId)
                .set(field("table_id", Long.class), request.tableId())
                .set(field("order_no", String.class), orderNo)
                .set(field("token_no", String.class), orderNo)
                .set(field("total", BigDecimal.class), request.total())
                .set(field("opened_at", OffsetDateTime.class), now)
                .set(field("created_by", Long.class), currentUser())
                .returning().fetchOne();
        if (row == null) {
            throw new IllegalStateException("Restaurant order was not created");
        }
        if (request.tableId() != null) {
            dsl.update(table("restaurant_tables"))
                    .set(field("status", String.class), "OCCUPIED")
                    .where(field("id", Long.class).eq(request.tableId()))
                    .and(field("organization_id", Long.class).eq(org)).execute();
        }
        return restaurantOrder(row);
    }

    @Transactional
    public RestaurantDto.RestaurantOrderResponse setOrderStatus(Long id, RestaurantDto.StatusRequest request) {
        Long org = requiredOrg();
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!status.matches("OPEN|SENT|PREPARING|READY|SERVED|CLOSED|CANCELLED")) {
            throw new IllegalArgumentException("Invalid restaurant order status");
        }
        Record row = dsl.update(table("restaurant_orders")).set(field("status", String.class), status)
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("id", Long.class).eq(id)).and(field("organization_id", Long.class).eq(org))
                .returning().fetchOne();
        if (row == null) {
            throw new IllegalArgumentException("Restaurant order was not found");
        }
        if ("CLOSED".equals(status) || "CANCELLED".equals(status)) {
            dsl.update(table("restaurant_tables")).set(field("status", String.class), "AVAILABLE")
                    .where(field("id", Long.class).eq(row.get("table_id", Long.class)))
                    .and(field("organization_id", Long.class).eq(org)).execute();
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

    private RestaurantDto.RestaurantTableResponse restaurantTable(Record r) {
        return new RestaurantDto.RestaurantTableResponse(
                r.get("id", Long.class), r.get("organization_id", Long.class), r.get("table_code", String.class),
                r.get("store_id", Long.class), r.get("capacity", Integer.class), r.get("status", String.class));
    }

    private RestaurantDto.RestaurantOrderResponse restaurantOrder(Record r) {
        return new RestaurantDto.RestaurantOrderResponse(
                r.get("id", Long.class), r.get("organization_id", Long.class), r.get("table_id", Long.class),
                r.get("order_no", String.class), r.get("status", String.class), r.get("total", BigDecimal.class));
    }
}
