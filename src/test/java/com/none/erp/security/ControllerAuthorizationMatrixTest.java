package com.none.erp.security;

import com.none.erp.address.presentation.rest.AddressController;
import com.none.erp.employee.presentation.rest.EmployeeController;
import com.none.erp.optional.presentation.rest.OptionalErpController;
import com.none.erp.organization.presentation.rest.OrganizationController;
import com.none.erp.register.presentation.rest.RegisterController;
import com.none.erp.register.presentation.rest.RegisterSessionController;
import com.none.erp.store.presentation.rest.StoreController;
import com.none.erp.support.PreAuthorityInspector;
import com.none.erp.synchronization.presentation.rest.SynchronizationController;
import com.none.erp.user.presentation.rest.UserController;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mechanical authorization guard for the sensitive REST controllers.
 *
 * <p>This test inspects the {@code @PreAuthorize} annotations by reflection instead of
 * booting a {@code @WebMvcTest} security slice. The sandbox has no Docker/Testcontainers,
 * so any Spring-context-backed security test would fail to start and could not run green
 * locally. Annotation inspection needs no application context, so the same deterministic
 * guard runs identically in CI and on a developer machine.
 *
 * <p>It pins two invariants per controller:
 * <ol>
 *   <li>every mapped handler method declares the exact authority the endpoint is meant to
 *       enforce (a typo or a copy-paste of the wrong permission fails the build), and</li>
 *   <li>no mapped handler method is left without an authority, so a newly added endpoint
 *       cannot silently ship unsecured.</li>
 * </ol>
 */
class ControllerAuthorizationMatrixTest {

    @Test
    void addressControllerEnforcesExpectedAuthorities() {
        assertAuthority(AddressController.class, "create", "addresses:create");
        assertAuthority(AddressController.class, "getById", "addresses:read");
        assertAuthority(AddressController.class, "getAll", "addresses:read");
        assertAuthority(AddressController.class, "update", "addresses:update");
        assertAuthority(AddressController.class, "delete", "addresses:delete");
        assertEveryMappedMethodIsSecured(AddressController.class);
    }

    @Test
    void employeeControllerEnforcesExpectedAuthorities() {
        assertAuthority(EmployeeController.class, "create", "employees:create");
        assertAuthority(EmployeeController.class, "getById", "employees:read");
        assertAuthority(EmployeeController.class, "getAll", "employees:read");
        assertAuthority(EmployeeController.class, "update", "employees:update");
        assertAuthority(EmployeeController.class, "delete", "employees:delete");
        assertEveryMappedMethodIsSecured(EmployeeController.class);
    }

    @Test
    void organizationControllerEnforcesExpectedAuthorities() {
        assertAuthority(OrganizationController.class, "create", "organizations:create");
        assertAuthority(OrganizationController.class, "getById", "organizations:view");
        assertAuthority(OrganizationController.class, "getAll", "organizations:access");
        assertAuthority(OrganizationController.class, "update", "organizations:update");
        assertEveryMappedMethodIsSecured(OrganizationController.class);
    }

    @Test
    void registerControllerEnforcesExpectedAuthorities() {
        assertAuthority(RegisterController.class, "create", "registers:create");
        assertAuthority(RegisterController.class, "getById", "registers:read");
        assertAuthority(RegisterController.class, "getAll", "registers:read");
        assertAuthority(RegisterController.class, "update", "registers:update");
        assertAuthority(RegisterController.class, "delete", "registers:delete");
        assertEveryMappedMethodIsSecured(RegisterController.class);
    }

    @Test
    void registerSessionControllerEnforcesExpectedAuthorities() {
        assertAuthority(RegisterSessionController.class, "openSession", "register-sessions:create");
        assertAuthority(RegisterSessionController.class, "closeSession", "register-sessions:update");
        assertAuthority(RegisterSessionController.class, "getById", "register-sessions:read");
        assertAuthority(RegisterSessionController.class, "getAll", "register-sessions:read");
        assertEveryMappedMethodIsSecured(RegisterSessionController.class);
    }

    @Test
    void storeControllerEnforcesExpectedAuthorities() {
        assertAuthority(StoreController.class, "create", "stores:create");
        assertAuthority(StoreController.class, "getById", "stores:read");
        assertAuthority(StoreController.class, "getAll", "stores:read");
        assertAuthority(StoreController.class, "update", "stores:update");
        assertAuthority(StoreController.class, "remove", "stores:remove");
        assertEveryMappedMethodIsSecured(StoreController.class);
    }

    @Test
    void synchronizationControllerEnforcesExpectedAuthorities() {
        assertAuthority(SynchronizationController.class, "registerDevice", "sync:manage");
        assertAuthority(SynchronizationController.class, "upload", "sync:write");
        assertAuthority(SynchronizationController.class, "download", "sync:read");
        assertAuthority(SynchronizationController.class, "status", "sync:read");
        assertAuthority(SynchronizationController.class, "checkpoint", "sync:write");
        assertAuthority(SynchronizationController.class, "conflicts", "sync:read");
        assertAuthority(SynchronizationController.class, "resolve", "sync:manage");
        assertAuthority(SynchronizationController.class, "health", "sync:read");
        assertEveryMappedMethodIsSecured(SynchronizationController.class);
    }

    @Test
    void userControllerEnforcesExpectedAuthorities() {
        assertAuthority(UserController.class, "create", "users:create");
        assertAuthority(UserController.class, "getById", "users:read");
        assertAuthority(UserController.class, "getAll", "users:read");
        assertAuthority(UserController.class, "update", "users:update");
        assertAuthority(UserController.class, "changePassword", "users:update");
        assertAuthority(UserController.class, "delete", "users:delete");
        assertEveryMappedMethodIsSecured(UserController.class);
    }

    /**
     * OptionalErpController declares a single class-level {@code @PreAuthorize} that applies
     * to every mapped method, so the authority is asserted on the type rather than per method.
     */
    @Test
    void optionalErpControllerEnforcesManageAuthorityAtClassLevel() {
        PreAuthorize classLevel = AnnotatedElementUtils.findMergedAnnotation(OptionalErpController.class, PreAuthorize.class);
        assertThat(classLevel).isNotNull();
        assertThat(classLevel.value()).isEqualTo("hasAuthority('optional-erp:manage')");
        assertEveryMappedMethodIsGuarded(OptionalErpController.class);
    }

    private void assertAuthority(Class<?> controller, String methodName, String expectedAuthority) {
        assertThat(findAuthority(controller, methodName))
                .as("%s.%s authority", controller.getSimpleName(), methodName)
                .isEqualTo(expectedAuthority);
    }

    private String findAuthority(Class<?> controller, String methodName) {
        Method method = findMappedMethod(controller, methodName);
        return PreAuthorityInspector.authorityOf(controller, methodName, method.getParameterTypes())
                .orElseThrow(() -> new AssertionError(
                        "%s.%s is missing @PreAuthorize".formatted(controller.getSimpleName(), methodName)));
    }

    private Method findMappedMethod(Class<?> controller, String methodName) {
        return PreAuthorityInspector.allSecuredMethods(controller).stream()
                .filter(m -> m.getName().equals(methodName))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "%s has no mapped handler named %s".formatted(controller.getSimpleName(), methodName)));
    }

    private void assertEveryMappedMethodIsSecured(Class<?> controller) {
        for (Method method : PreAuthorityInspector.allSecuredMethods(controller)) {
            PreAuthorize methodLevel = AnnotatedElementUtils.findMergedAnnotation(method, PreAuthorize.class);
            assertThat(methodLevel)
                    .as("%s.%s must declare @PreAuthorize", controller.getSimpleName(), method.getName())
                    .isNotNull();
        }
    }

    private void assertEveryMappedMethodIsGuarded(Class<?> controller) {
        PreAuthorize classLevel = AnnotatedElementUtils.findMergedAnnotation(controller, PreAuthorize.class);
        for (Method method : PreAuthorityInspector.allSecuredMethods(controller)) {
            PreAuthorize methodLevel = AnnotatedElementUtils.findMergedAnnotation(method, PreAuthorize.class);
            boolean guarded = methodLevel != null || classLevel != null;
            assertThat(guarded)
                    .as("%s.%s must be guarded by a method- or class-level @PreAuthorize",
                            controller.getSimpleName(), method.getName())
                    .isTrue();
        }
    }
}
