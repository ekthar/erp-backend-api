package com.none.erp.restaurant.application.service;

import com.none.erp.restaurant.application.dto.RestaurantDto.CreateRestaurantOrderRequest;
import com.none.erp.restaurant.application.dto.RestaurantDto.CreateRestaurantTableRequest;
import com.none.erp.restaurant.application.dto.RestaurantDto.StatusRequest;
import com.none.erp.restaurant.domain.repository.RestaurantRepository;
import com.none.erp.restaurant.domain.repository.RestaurantRepository.RestaurantOrderRow;
import com.none.erp.restaurant.domain.repository.RestaurantRepository.RestaurantTableRow;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit coverage for {@link RestaurantService} against the {@link RestaurantRepository} port:
 * org-context guards, status validation, null-row failure branches, the org-membership rejection
 * on createOrder, and the table state transitions (OCCUPIED on order create, AVAILABLE on
 * close/cancel).
 */
@ExtendWith(MockitoExtension.class)
class RestaurantServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    private RestaurantRepository restaurantRepository;

    private RestaurantService service;

    @BeforeEach
    void setUp() {
        service = new RestaurantService(restaurantRepository);
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void createTableThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(restaurantRepository.insertTable(any(), any(), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createTable(new CreateRestaurantTableRequest("T1", 3L, 4)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Restaurant table was not created");
    }

    @Test
    void createTableReturnsResponseOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(restaurantRepository.insertTable(eq(ORG_ID), eq(3L), eq("T1"), eq(4)))
                .thenReturn(Optional.of(new RestaurantTableRow(11L, ORG_ID, "T1", 3L, 4, "AVAILABLE")));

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
        when(restaurantRepository.tableExistsInOrganization(5L, ORG_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.createOrder(new CreateRestaurantOrderRequest(5L, BigDecimal.TEN)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not belong to the organization");
    }

    @Test
    void createOrderThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(restaurantRepository.tableExistsInOrganization(5L, ORG_ID)).thenReturn(true);
        when(restaurantRepository.findTableStatus(5L, ORG_ID)).thenReturn(Optional.of("AVAILABLE"));
        when(restaurantRepository.findTableStoreId(5L)).thenReturn(3L);
        when(restaurantRepository.nextOrderNumber()).thenReturn(1L);
        when(restaurantRepository.insertOrder(eq(ORG_ID), any(), eq(5L), any(), eq(BigDecimal.TEN), any(), any()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createOrder(new CreateRestaurantOrderRequest(5L, BigDecimal.TEN)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Restaurant order was not created");
    }

    @Test
    void createOrderMarksTableOccupiedOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(restaurantRepository.tableExistsInOrganization(5L, ORG_ID)).thenReturn(true);
        when(restaurantRepository.findTableStatus(5L, ORG_ID)).thenReturn(Optional.of("AVAILABLE"));
        when(restaurantRepository.findTableStoreId(5L)).thenReturn(3L);
        when(restaurantRepository.nextOrderNumber()).thenReturn(1L);
        when(restaurantRepository.insertOrder(eq(ORG_ID), any(), eq(5L), any(), eq(BigDecimal.TEN), any(), any()))
                .thenReturn(Optional.of(new RestaurantOrderRow(21L, ORG_ID, 5L, "RO-1", "OPEN", BigDecimal.TEN)));

        service.createOrder(new CreateRestaurantOrderRequest(5L, BigDecimal.TEN));

        // The order number now comes from the DB sequence and the store is derived from the table.
        verify(restaurantRepository).nextOrderNumber();
        verify(restaurantRepository).insertOrder(eq(ORG_ID), eq(3L), eq(5L), eq("RO-1"), eq(BigDecimal.TEN), any(), any());
        // The follow-up update flips the table to OCCUPIED.
        verify(restaurantRepository).updateTableStatus(5L, ORG_ID, "OCCUPIED");
    }

    @Test
    void createOrderRejectsTableThatIsNotAvailable() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(restaurantRepository.tableExistsInOrganization(5L, ORG_ID)).thenReturn(true);
        when(restaurantRepository.findTableStatus(5L, ORG_ID)).thenReturn(Optional.of("OCCUPIED"));

        assertThatThrownBy(() -> service.createOrder(new CreateRestaurantOrderRequest(5L, BigDecimal.TEN)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not available");
    }

    @Test
    void createOrderRejectsTableWithoutAnAssignedStore() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(restaurantRepository.tableExistsInOrganization(5L, ORG_ID)).thenReturn(true);
        when(restaurantRepository.findTableStatus(5L, ORG_ID)).thenReturn(Optional.of("AVAILABLE"));
        when(restaurantRepository.findTableStoreId(5L)).thenReturn(null);

        assertThatThrownBy(() -> service.createOrder(new CreateRestaurantOrderRequest(5L, BigDecimal.TEN)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no store assigned");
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
        when(restaurantRepository.findOrderStatus(1L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.setOrderStatus(1L, new StatusRequest("served")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Restaurant order was not found");
    }

    @Test
    void setOrderStatusRejectsIllegalTransition() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(restaurantRepository.findOrderStatus(1L, ORG_ID)).thenReturn(Optional.of("CLOSED"));

        assertThatThrownBy(() -> service.setOrderStatus(1L, new StatusRequest("served")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Illegal restaurant order status transition from CLOSED to SERVED");
        verify(restaurantRepository, never()).updateOrderStatus(any(), any(), any(), any());
    }

    @Test
    void setOrderStatusReleasesTableOnClosed() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(restaurantRepository.findOrderStatus(1L, ORG_ID)).thenReturn(Optional.of("SERVED"));
        when(restaurantRepository.updateOrderStatus(eq(1L), eq(ORG_ID), eq("CLOSED"), any()))
                .thenReturn(Optional.of(new RestaurantOrderRow(21L, ORG_ID, 5L, "RO-1", "CLOSED", BigDecimal.TEN)));

        service.setOrderStatus(1L, new StatusRequest("closed"));

        // Closing the order frees the table back to AVAILABLE.
        verify(restaurantRepository).updateTableStatus(5L, ORG_ID, "AVAILABLE");
    }
}
