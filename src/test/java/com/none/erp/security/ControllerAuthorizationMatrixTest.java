package com.none.erp.security;

import com.none.erp.address.presentation.rest.AddressController;
import com.none.erp.auth.presentation.rest.SessionController;
import com.none.erp.barcode.presentation.rest.BarcodeController;
import com.none.erp.onboarding.presentation.rest.OnboardingController;
import com.none.erp.employee.presentation.rest.EmployeeAttendanceController;
import com.none.erp.employee.presentation.rest.EmployeeController;
import com.none.erp.employee.presentation.rest.EmployeeSalaryRunController;
import com.none.erp.organization.presentation.rest.OrganizationController;
import com.none.erp.register.presentation.rest.RegisterController;
import com.none.erp.register.presentation.rest.RegisterSessionController;
import com.none.erp.restaurant.presentation.rest.RestaurantController;
import com.none.erp.servicejob.presentation.rest.ServiceJobController;
import com.none.erp.store.presentation.rest.StoreController;
import com.none.erp.support.PreAuthorityInspector;
import com.none.erp.synchronization.presentation.rest.SynchronizationOperationsController;
import com.none.erp.synchronization.presentation.rest.SynchronizationTransactionController;
import com.none.erp.user.presentation.rest.UserController;
import com.none.erp.weighing.presentation.rest.WeighingController;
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
        // create moved to the onboarding module (OnboardingController) with first-run
        // provisioning; the organization controller keeps read/update only.
        assertAuthority(OrganizationController.class, "getById", "organizations:view");
        assertAuthority(OrganizationController.class, "getAll", "organizations:access");
        assertAuthority(OrganizationController.class, "update", "organizations:update");
        assertEveryMappedMethodIsSecured(OrganizationController.class);
    }

    @Test
    void onboardingControllerEnforcesExpectedAuthorities() {
        assertAuthority(OnboardingController.class, "create", "organizations:create");
        assertEveryMappedMethodIsSecured(OnboardingController.class);
    }

    @Test
    void barcodeControllerEnforcesExpectedAuthorities() {
        assertAuthority(BarcodeController.class, "lookup", "barcodes:lookup");
        assertAuthority(BarcodeController.class, "getProductBarcodes", "barcodes:read");
        assertAuthority(BarcodeController.class, "replaceManualBarcode", "barcodes:update");
        assertAuthority(BarcodeController.class, "printLabels", "barcodes:print");
        assertAuthority(BarcodeController.class, "previewLabel", "barcodes:print");
        assertEveryMappedMethodIsSecured(BarcodeController.class);
    }

    @Test
    void weighingControllerEnforcesExpectedAuthorities() {
        assertAuthority(WeighingController.class, "importCsv", "weighing:import");
        assertAuthority(WeighingController.class, "list", "weighing:read");
        assertAuthority(WeighingController.class, "get", "weighing:read");
        assertEveryMappedMethodIsSecured(WeighingController.class);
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
    void synchronizationTransactionControllerEnforcesExpectedAuthorities() {
        assertAuthority(SynchronizationTransactionController.class, "upload", "sync:write");
        assertAuthority(SynchronizationTransactionController.class, "download", "sync:read");
        assertAuthority(SynchronizationTransactionController.class, "status", "sync:read");
        assertAuthority(SynchronizationTransactionController.class, "checkpoint", "sync:write");
        assertEveryMappedMethodIsSecured(SynchronizationTransactionController.class);
    }

    @Test
    void synchronizationOperationsControllerEnforcesExpectedAuthorities() {
        assertAuthority(SynchronizationOperationsController.class, "registerDevice", "sync:manage");
        assertAuthority(SynchronizationOperationsController.class, "health", "sync:read");
        assertAuthority(SynchronizationOperationsController.class, "conflicts", "sync:read");
        assertAuthority(SynchronizationOperationsController.class, "resolve", "sync:manage");
        assertEveryMappedMethodIsSecured(SynchronizationOperationsController.class);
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
     * The former OptionalErpController was split into module-owned controllers
     * (servicejob / restaurant / employee payroll), each enforcing its authority per method.
     */
    @Test
    void serviceJobControllerEnforcesExpectedAuthorities() {
        assertAuthority(ServiceJobController.class, "create", "service-jobs:manage");
        assertAuthority(ServiceJobController.class, "setStatus", "service-jobs:manage");
        assertEveryMappedMethodIsSecured(ServiceJobController.class);
    }

    @Test
    void restaurantControllerEnforcesExpectedAuthorities() {
        assertAuthority(RestaurantController.class, "createTable", "restaurant:manage");
        assertAuthority(RestaurantController.class, "createOrder", "restaurant:manage");
        assertAuthority(RestaurantController.class, "setOrderStatus", "restaurant:manage");
        assertEveryMappedMethodIsSecured(RestaurantController.class);
    }

    @Test
    void employeeAttendanceControllerEnforcesExpectedAuthorities() {
        assertAuthority(EmployeeAttendanceController.class, "record", "employees:attendance");
        assertEveryMappedMethodIsSecured(EmployeeAttendanceController.class);
    }

    @Test
    void employeeSalaryRunControllerEnforcesExpectedAuthorities() {
        assertAuthority(EmployeeSalaryRunController.class, "create", "employees:payroll");
        assertAuthority(EmployeeSalaryRunController.class, "approve", "employees:payroll");
        assertEveryMappedMethodIsSecured(EmployeeSalaryRunController.class);
    }

    @Test
    void sessionControllerEnforcesExpectedAuthorities() {
        assertAuthority(SessionController.class, "list", "auth:sessions:manage");
        assertAuthority(SessionController.class, "revokeOne", "auth:sessions:manage");
        assertAuthority(SessionController.class, "revokeAllOthers", "auth:sessions:manage");
        assertEveryMappedMethodIsSecured(SessionController.class);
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
}
