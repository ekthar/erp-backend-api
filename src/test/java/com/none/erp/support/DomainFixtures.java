package com.none.erp.support;

import com.none.erp.address.domain.model.Address;
import com.none.erp.employee.domain.model.Employee;
import com.none.erp.organization.domain.model.Organization;
import com.none.erp.register.domain.model.Register;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.store.domain.model.Store;
import com.none.erp.user.domain.model.User;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Lightweight static factories for domain objects used across multiple test classes.
 * Defaults are sensible; callers override only what matters for each scenario.
 */
public final class DomainFixtures {

    private static final OffsetDateTime NOW = OffsetDateTime.now();

    private DomainFixtures() {
    }

    // ---- Organization ----

    public static Organization organization(Long id, Long orgId) {
        return organization(id, "ORG-" + id, "Organization " + id, orgId);
    }

    public static Organization organization(Long id, String code, String name, Long orgId) {
        return new Organization(id, code, name, name + " Ltd.", "USD", "UTC", true, NOW, NOW);
    }

    // ---- Store ----

    public static Store store(Long id, Long orgId) {
        return store(id, orgId, "STORE-" + id, "Store " + id);
    }

    public static Store store(Long id, Long orgId, String code, String name) {
        return new Store(id, orgId, code, name, null, "+1000000000", "store@test.local",
                null, true, NOW, NOW, 1L, null);
    }

    // ---- Employee ----

    public static Employee employee(Long id, Long orgId) {
        return employee(id, orgId, "EMP-" + id, "Employee " + id);
    }

    public static Employee employee(Long id, Long orgId, String employeeCode, String name) {
        return new Employee(id, orgId, employeeCode, name, "+1000000000", "Staff", true, NOW, NOW);
    }

    // ---- User ----

    public static User user(Long id, Long orgId) {
        return user(id, orgId, "user" + id, "user" + id + "@test.local");
    }

    public static User user(Long id, Long orgId, String username, String email) {
        return new User(id, orgId, username, email, "+1000000000",
                "$2a$10$placeholder", username, true, NOW, NOW);
    }

    // ---- Register ----

    public static Register register(Long id, Long orgId, Long storeId) {
        return register(id, orgId, storeId, "REG-" + id, "Register " + id);
    }

    public static Register register(Long id, Long orgId, Long storeId, String code, String name) {
        return new Register(id, orgId, storeId, null, code, name,
                null, null, null, null, true, 1L, null, NOW, NOW);
    }

    // ---- RegisterSession ----

    public static RegisterSession openSession(Long id, Long registerId, Long openedBy) {
        return new RegisterSession(id, registerId, null, openedBy, null,
                null, null, NOW, null,
                BigDecimal.valueOf(500), null, null, null,
                "OPEN", LocalDate.now(), NOW, NOW);
    }

    public static RegisterSession closedSession(Long id, Long registerId, Long openedBy, Long closedBy) {
        return new RegisterSession(id, registerId, null, openedBy, null,
                closedBy, null, NOW, NOW.plusHours(8),
                BigDecimal.valueOf(500), BigDecimal.valueOf(1200), BigDecimal.valueOf(1180),
                BigDecimal.valueOf(-20), "CLOSED", LocalDate.now(), NOW, NOW.plusHours(8));
    }

    // ---- Address ----

    public static Address address(Long id, Long orgId, Long storeId) {
        return address(id, orgId, storeId, "123 Main St", "Metropolis");
    }

    public static Address address(Long id, Long orgId, Long storeId, String street, String city) {
        return new Address(id, orgId, storeId, 1L, null, street, city,
                "State", "Country", "10001", true, NOW, NOW);
    }
}
