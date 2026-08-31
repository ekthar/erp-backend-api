package com.none.erp.restaurant.application.service;

import com.none.erp.restaurant.application.dto.RestaurantDto.CreateRestaurantOrderRequest;
import com.none.erp.restaurant.application.dto.RestaurantDto.CreateRestaurantTableRequest;
import com.none.erp.restaurant.application.dto.RestaurantDto.StatusRequest;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.InsertResultStep;
import org.jooq.InsertReturningStep;
import org.jooq.InsertSetMoreStep;
import org.jooq.InsertSetStep;
import org.jooq.Record;
import org.jooq.Select;
import org.jooq.UpdateConditionStep;
import org.jooq.UpdateResultStep;
import org.jooq.UpdateReturningStep;
import org.jooq.UpdateSetFirstStep;
import org.jooq.UpdateSetMoreStep;
import org.jooq.UpdateWhereStep;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * Builder-mock coverage for {@link RestaurantService} (same DSLContext-direct style as
 * {@code ServiceJobServiceTest}): org-context guards, status validation, null-row failure
 * branches, the org-membership rejection on createOrder, and the table state transitions
 * (OCCUPIED on order create, AVAILABLE on close/cancel).
 */
@ExtendWith(MockitoExtension.class)
class RestaurantServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    private DSLContext dsl;
    private RestaurantService service;

    private InsertSetStep<Record> insertBuilder;
    private UpdateSetFirstStep<Record> updateBuilder;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        dsl = mock(DSLContext.class);
        service = new RestaurantService(dsl);

        insertBuilder = mock(InsertSetStep.class, withSettings()
                .defaultAnswer(RETURNS_SELF)
                .extraInterfaces(InsertSetMoreStep.class, InsertReturningStep.class, InsertResultStep.class));
        lenient().doReturn(insertBuilder).when(dsl).insertInto(any(org.jooq.Table.class));
        lenient().doReturn(insertBuilder).when(insertBuilder).set(any(Field.class), nullable(Object.class));
        lenient().doReturn(insertBuilder).when((InsertReturningStep<Record>) insertBuilder).returning();
        lenient().doReturn(insertBuilder).when((InsertReturningStep<Record>) insertBuilder)
                .returning(any(Field.class));

        updateBuilder = mock(UpdateSetFirstStep.class, withSettings()
                .defaultAnswer(RETURNS_SELF)
                .extraInterfaces(UpdateSetMoreStep.class, UpdateConditionStep.class,
                        UpdateReturningStep.class, UpdateResultStep.class));
        lenient().doReturn(updateBuilder).when(dsl).update(any(org.jooq.Table.class));
        lenient().doReturn(updateBuilder).when((UpdateSetMoreStep<Record>) updateBuilder)
                .set(any(Field.class), nullable(Object.class));
        lenient().doReturn(updateBuilder).when((UpdateWhereStep<Record>) updateBuilder)
                .where(any(org.jooq.Condition.class));
        lenient().doReturn(updateBuilder).when((UpdateConditionStep<Record>) updateBuilder)
                .and(any(org.jooq.Condition.class));
        lenient().doReturn(updateBuilder).when((UpdateReturningStep<Record>) updateBuilder).returning();
        lenient().when(((UpdateResultStep<Record>) updateBuilder).execute()).thenReturn(1);
    }

    private InsertResultStep<Record> insertResult() {
        return (InsertResultStep<Record>) insertBuilder;
    }

    private UpdateResultStep<Record> updateResult() {
        return (UpdateResultStep<Record>) updateBuilder;
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void createTableThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(insertResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.createTable(new CreateRestaurantTableRequest("T1", 3L, 4)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Restaurant table was not created");
    }

    @Test
    void createTableReturnsResponseOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Record row = mock(Record.class);
        lenient().when(row.get("id", Long.class)).thenReturn(11L);
        lenient().when(row.get("capacity", Integer.class)).thenReturn(4);
        when(insertResult().fetchOne()).thenReturn(row);

        var response = service.createTable(new CreateRestaurantTableRequest("T1", 3L, 4));

        assertThat(response.id()).isEqualTo(11L);
        assertThat(response.capacity()).isEqualTo(4);
    }

    @Test
    void createTableRequiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.createTable(new CreateRestaurantTableRequest("T1", 3L, 4)))
                .isInstanceOf(MissingOrganizationContextException.class);
    }

    @Test
    void createOrderRejectsTableNotInOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(false);

        assertThatThrownBy(() -> service.createOrder(new CreateRestaurantOrderRequest(5L, BigDecimal.TEN)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not belong to the organization");
    }

    @Test
    void createOrderThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        when(insertResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.createOrder(new CreateRestaurantOrderRequest(5L, BigDecimal.TEN)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Restaurant order was not created");
    }

    @Test
    void createOrderMarksTableOccupiedOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        Record row = mock(Record.class);
        when(insertResult().fetchOne()).thenReturn(row);

        service.createOrder(new CreateRestaurantOrderRequest(5L, BigDecimal.TEN));

        // A follow-up UPDATE flips the table to OCCUPIED.
        verify(updateResult()).execute();
    }

    @Test
    void setOrderStatusRejectsInvalidStatus() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);

        assertThatThrownBy(() -> service.setOrderStatus(1L, new StatusRequest("nope")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid restaurant order status");
    }

    @Test
    void setOrderStatusThrowsWhenRowNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(updateResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.setOrderStatus(1L, new StatusRequest("served")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Restaurant order was not found");
    }

    @Test
    void setOrderStatusReleasesTableOnClosed() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Record row = mock(Record.class);
        lenient().when(row.get("table_id", Long.class)).thenReturn(5L);
        when(updateResult().fetchOne()).thenReturn(row);

        service.setOrderStatus(1L, new StatusRequest("closed"));

        // Closing the order frees the table back to AVAILABLE via a second UPDATE.execute().
        verify(updateResult()).execute();
    }
}
