package com.none.erp.servicejob.application.service;

import com.none.erp.servicejob.application.dto.ServiceJobDto.CreateServiceJobRequest;
import com.none.erp.servicejob.application.dto.ServiceJobDto.StatusRequest;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.InsertResultStep;
import org.jooq.InsertReturningStep;
import org.jooq.InsertSetMoreStep;
import org.jooq.InsertSetStep;
import org.jooq.Record;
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

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.nullable;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * {@link ServiceJobService} talks to jOOQ's DSLContext directly rather than through a domain
 * repository. The write chains (insertInto/set.../returning and update/set.../where/and.../
 * returning) are wired through RETURNS_SELF builder mocks: RETURNS_SELF makes every overloaded
 * set(...) call return the same builder, which sidesteps the ambiguous set(Field, value)
 * overloads that make re-declaring the full chain inside a when(...) impossible. Each test only
 * stubs the terminal fetchOne to return either null (failure branch) or a Record (happy path).
 */
@ExtendWith(MockitoExtension.class)
class ServiceJobServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    private DSLContext dsl;
    private ServiceJobService service;

    private InsertSetStep<Record> insertBuilder;
    private UpdateSetFirstStep<Record> updateBuilder;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        dsl = mock(DSLContext.class);
        service = new ServiceJobService(dsl);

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
}
