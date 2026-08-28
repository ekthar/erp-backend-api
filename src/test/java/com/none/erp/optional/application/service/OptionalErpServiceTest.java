package com.none.erp.optional.application.service;

import com.none.erp.optional.application.dto.OptionalErpDto.AttendanceRequest;
import com.none.erp.optional.application.dto.OptionalErpDto.CreateRestaurantOrderRequest;
import com.none.erp.optional.application.dto.OptionalErpDto.CreateRestaurantTableRequest;
import com.none.erp.optional.application.dto.OptionalErpDto.CreateServiceJobRequest;
import com.none.erp.optional.application.dto.OptionalErpDto.SalaryRunRequest;
import com.none.erp.optional.application.dto.OptionalErpDto.StatusRequest;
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
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.withSettings;

/**
 * OptionalErpService talks to jOOQ's DSLContext directly rather than through a domain repository.
 * The write chains (insertInto/set.../returning/fetchOne and update/set.../where/and.../returning/
 * fetchOne) are wired through RETURNS_SELF builder mocks: RETURNS_SELF makes every overloaded set(...)
 * call return the same builder, which sidesteps the ambiguous set(Field, value) overloads that make
 * re-declaring the full chain inside a when(...) impossible. Each test then only has to stub the
 * terminal fetchOne to return either null (failure branch) or a Record (happy path), and fetchExists
 * for the createOrder org-membership guard.
 * Coverage targets the requiredOrg()/MissingOrganizationContextException guard, the status-regex and
 * salary-period validation branches, the org-membership rejection on createOrder, the null-row failure
 * branches, and the table state transitions (OCCUPIED on order create, AVAILABLE on close/cancel).
 */
@ExtendWith(MockitoExtension.class)
class OptionalErpServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    private DSLContext dsl;
    private OptionalErpService service;

    // A single builder mock per chain, whose PRIMARY type is the entry interface returned by
    // insertInto()/update() (so Mockito accepts it as the return value), carrying the later step
    // interfaces as extra interfaces. RETURNS_SELF then answers every set()/where()/and()/returning()
    // call with the same mock (each of those returns a type the mock implements), which sidesteps the
    // ambiguous overloaded set(Field, value) signatures. Only the terminal fetchOne() returns a
    // non-self type (Record), so it is null by default (failure branch) or stubbed per test.
    private InsertSetStep<Record> insertBuilder;
    private UpdateSetFirstStep<Record> updateBuilder;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        dsl = mock(DSLContext.class);
        service = new OptionalErpService(dsl);

        insertBuilder = mock(InsertSetStep.class, withSettings()
                .defaultAnswer(RETURNS_SELF)
                .extraInterfaces(InsertSetMoreStep.class, InsertReturningStep.class, InsertResultStep.class));
        lenient().doReturn(insertBuilder).when(dsl).insertInto(any(org.jooq.Table.class));
        // RETURNS_SELF keys off the mock's primary type only, so the set(Field, value) overload
        // (which returns InsertSetMoreStep) is self-returned explicitly. Object as the value type
        // disambiguates it from the set(Field, Field) / set(Field, Select) overloads.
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
        // where()/and()/returning() return step types the mock's primary type is not assignable to,
        // so RETURNS_SELF cannot self-return them; wire them explicitly to the same mock.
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

    // ---- createJob ----

    @Test
    void createJobThrowsWhenNoOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID); // org is null for superadmin context

        assertThatThrownBy(() -> service.createJob(new CreateServiceJobRequest(1L, "  fix printer  ")))
                .isInstanceOf(MissingOrganizationContextException.class);
    }

    @Test
    void createJobThrowsWhenInsertReturnsNullId() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(insertResult().fetchOne(any(Field.class))).thenReturn(null);

        assertThatThrownBy(() -> service.createJob(new CreateServiceJobRequest(1L, "fix printer")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Service job was not created");
    }

    // ---- setJobStatus ----

    @Test
    void setJobStatusRejectsInvalidStatus() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);

        assertThatThrownBy(() -> service.setJobStatus(1L, new StatusRequest("bogus")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid service job status");
    }

    @Test
    void setJobStatusThrowsWhenRowNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(updateResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.setJobStatus(1L, new StatusRequest("closed")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Service job was not found");
    }

    @Test
    void setJobStatusRequiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.setJobStatus(1L, new StatusRequest("closed")))
                .isInstanceOf(MissingOrganizationContextException.class);
    }

    // ---- createTable ----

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

    // ---- createOrder ----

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

    // ---- setOrderStatus ----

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

    // ---- recordAttendance ----

    @Test
    void recordAttendanceThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(insertResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.recordAttendance(
                new AttendanceRequest(9L, LocalDate.now(), "present", null, null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Attendance was not recorded");
    }

    @Test
    void recordAttendanceReturnsResponseOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Record row = mock(Record.class);
        lenient().when(row.get("id", Long.class)).thenReturn(11L);
        when(insertResult().fetchOne()).thenReturn(row);

        var response = service.recordAttendance(
                new AttendanceRequest(9L, LocalDate.now(), "present", null, null, null));

        assertThat(response.id()).isEqualTo(11L);
    }

    // ---- createSalaryRun ----

    @Test
    void createSalaryRunRejectsPeriodEndBeforeStart() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);

        assertThatThrownBy(() -> service.createSalaryRun(new SalaryRunRequest(
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1), BigDecimal.TEN)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Salary period is invalid");
    }

    @Test
    void createSalaryRunThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(insertResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.createSalaryRun(new SalaryRunRequest(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), BigDecimal.TEN)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Salary run was not created");
    }

    // ---- approveSalaryRun ----

    @Test
    void approveSalaryRunThrowsWhenDraftNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(updateResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.approveSalaryRun(1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Draft salary run was not found");
    }

    @Test
    void approveSalaryRunRequiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.approveSalaryRun(1L))
                .isInstanceOf(MissingOrganizationContextException.class);
    }
}
