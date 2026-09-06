package com.none.erp.customer.infrastructure.persistence.jooq;

import com.none.erp.customer.domain.model.Customer;
import com.none.erp.customer.domain.model.CustomerAddress;
import com.none.erp.customer.domain.model.CustomerGroup;
import com.none.erp.customer.domain.repository.CustomerRepository;
import com.none.erp.shared.infrastructure.crypto.PiiCryptoService;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqCustomerRepository implements CustomerRepository {
    private static final Table<Record> PARTIES = table("parties");
    private static final Table<Record> CUSTOMERS = table("customers");
    private static final Table<Record> GROUPS = table("customer_groups");
    private static final Table<Record> ADDRESSES = table("party_addresses");
    private final DSLContext dsl;
    private final PiiCryptoService piiCryptoService;

    public JooqCustomerRepository(DSLContext dsl, PiiCryptoService piiCryptoService) {
        this.dsl = dsl;
        this.piiCryptoService = piiCryptoService;
    }

    @Override
    public boolean codeExists(Long organizationId, String code, Long excludingId) {
        Condition condition = field("organization_id", Long.class).eq(organizationId)
                .and(field("code", String.class).eq(code));
        if (excludingId != null) condition = condition.and(field("id", Long.class).ne(excludingId));
        return dsl.fetchExists(dsl.selectOne().from(PARTIES).where(condition));
    }

    @Override
    public boolean groupExists(Long organizationId, Long groupId) {
        return dsl.fetchExists(dsl.selectOne().from(GROUPS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(groupId)));
    }

    @Override
    public Customer create(Customer customer) {
        Record party = dsl.insertInto(PARTIES)
                .set(field("organization_id", Long.class), customer.getOrganizationId())
                .set(field("party_type", String.class), "CUSTOMER")
                .set(field("code", String.class), customer.getCode())
                .set(field("legal_name", String.class), customer.getLegalName())
                .set(field("display_name", String.class), customer.getDisplayName())
                .set(field("tax_number", String.class), customer.getTaxNumber())
                // Phone/email are PII: sealed with AES-256-GCM before they touch the database
                // (plaintext in DEGRADED mode when no key is configured).
                .set(field("phone", String.class), piiCryptoService.encrypt(customer.getPhone()))
                .set(field("email", String.class), piiCryptoService.encrypt(customer.getEmail()))
                .set(field("is_active", Boolean.class), customer.isActive())
                .set(field("created_at", OffsetDateTime.class), customer.getCreatedAt())
                .set(field("updated_at", OffsetDateTime.class), customer.getUpdatedAt())
                .set(field("created_by", Long.class), customer.getCreatedBy())
                .set(field("updated_by", Long.class), customer.getUpdatedBy())
                .returning(field("id", Long.class)).fetchOne();
        if (party == null) throw new IllegalStateException("Customer party was not created");
        Long id = party.get(field("id", Long.class));
        dsl.insertInto(CUSTOMERS)
                .set(field("party_id", Long.class), id)
                .set(field("customer_group_id", Long.class), customer.getCustomerGroupId())
                .set(field("credit_limit", BigDecimal.class), customer.getCreditLimit())
                .set(field("credit_days", Integer.class), customer.getCreditDays())
                .set(field("customer_type", String.class), customer.getCustomerType())
                .set(field("bill_wise_enabled", Boolean.class), customer.isBillWiseEnabled())
                .set(field("route_code", String.class), customer.getRouteCode())
                .set(field("ecommerce_flag", Boolean.class), customer.isEcommerceFlag())
                .set(field("created_at", OffsetDateTime.class), customer.getCreatedAt())
                .set(field("updated_at", OffsetDateTime.class), customer.getUpdatedAt())
                .set(field("version", Long.class), 0L)
                .execute();
        return findById(customer.getOrganizationId(), id).orElseThrow(() -> new IllegalStateException("Customer was not reloaded"));
    }

    @Override
    public Optional<Customer> findById(Long organizationId, Long id) {
        return dsl.select(customerColumns())
                .from(PARTIES).join(CUSTOMERS).on(field("parties.id", Long.class).eq(field("customers.party_id", Long.class)))
                .where(JooqConditions.organizationScope(field("parties.organization_id", Long.class), organizationId))
                .and(field("parties.id", Long.class).eq(id))
                .and(field("parties.party_type", String.class).eq("CUSTOMER"))
                .fetchOptional(this::mapCustomer);
    }

    @Override
    public List<Customer> findAll(Long organizationId, String search, Boolean active, int limit, int offset) {
        return dsl.select(customerColumns())
                .from(PARTIES).join(CUSTOMERS).on(field("parties.id", Long.class).eq(field("customers.party_id", Long.class)))
                .where(customerCondition(organizationId, search, active))
                .orderBy(field("parties.id", Long.class).desc())
                .limit(limit).offset(offset).fetch(this::mapCustomer);
    }

    /**
     * Explicit column projection for the parties+customers join. A bare {@code select *}
     * would return two unlabeled {@code created_at}/{@code updated_at} columns (one per
     * table); jOOQ then resolves those names to the first match while logging an
     * "Ambiguous match found" SQLWarning. Aliasing each column to its plain name keeps
     * {@link #mapCustomer} lookups unqualified and makes the read deterministic: the
     * party row is the audit-bearing record, so created_at/updated_at/created_by/updated_by
     * intentionally come from PARTIES (both rows are written with the same timestamps).
     */
    private static List<Field<?>> customerColumns() {
        return List.of(
                field("parties.id", Long.class).as("id"),
                field("parties.organization_id", Long.class).as("organization_id"),
                field("parties.code", String.class).as("code"),
                field("parties.legal_name", String.class).as("legal_name"),
                field("parties.display_name", String.class).as("display_name"),
                field("parties.tax_number", String.class).as("tax_number"),
                field("parties.phone", String.class).as("phone"),
                field("parties.email", String.class).as("email"),
                field("customers.customer_group_id", Long.class).as("customer_group_id"),
                field("customers.credit_limit", BigDecimal.class).as("credit_limit"),
                field("customers.credit_days", Integer.class).as("credit_days"),
                field("customers.customer_type", String.class).as("customer_type"),
                field("customers.bill_wise_enabled", Boolean.class).as("bill_wise_enabled"),
                field("customers.route_code", String.class).as("route_code"),
                field("customers.ecommerce_flag", Boolean.class).as("ecommerce_flag"),
                field("parties.is_active", Boolean.class).as("is_active"),
                field("customers.version", Long.class).as("version"),
                field("parties.created_at", OffsetDateTime.class).as("created_at"),
                field("parties.updated_at", OffsetDateTime.class).as("updated_at"),
                field("parties.created_by", Long.class).as("created_by"),
                field("parties.updated_by", Long.class).as("updated_by"));
    }

    @Override
    public long count(Long organizationId, String search, Boolean active) {
        Long count = dsl.selectCount().from(PARTIES).join(CUSTOMERS)
                .on(field("parties.id", Long.class).eq(field("customers.party_id", Long.class)))
                .where(customerCondition(organizationId, search, active)).fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public Optional<Customer> update(Customer customer, Long expectedVersion) {
        int partyUpdated = dsl.update(PARTIES)
                .set(field("legal_name", String.class), customer.getLegalName())
                .set(field("display_name", String.class), customer.getDisplayName())
                .set(field("tax_number", String.class), customer.getTaxNumber())
                .set(field("phone", String.class), piiCryptoService.encrypt(customer.getPhone()))
                .set(field("email", String.class), piiCryptoService.encrypt(customer.getEmail()))
                .set(field("updated_at", OffsetDateTime.class), customer.getUpdatedAt())
                .set(field("updated_by", Long.class), customer.getUpdatedBy())
                .where(field("id", Long.class).eq(customer.getId()))
                .and(field("organization_id", Long.class).eq(customer.getOrganizationId()))
                .and(field("party_type", String.class).eq("CUSTOMER")).execute();
        if (partyUpdated == 0) return Optional.empty();
        int updated = dsl.update(CUSTOMERS)
                .set(field("customer_group_id", Long.class), customer.getCustomerGroupId())
                .set(field("credit_limit", BigDecimal.class), customer.getCreditLimit())
                .set(field("credit_days", Integer.class), customer.getCreditDays())
                .set(field("customer_type", String.class), customer.getCustomerType())
                .set(field("bill_wise_enabled", Boolean.class), customer.isBillWiseEnabled())
                .set(field("route_code", String.class), customer.getRouteCode())
                .set(field("ecommerce_flag", Boolean.class), customer.isEcommerceFlag())
                .set(field("updated_at", OffsetDateTime.class), customer.getUpdatedAt())
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("party_id", Long.class).eq(customer.getId()))
                .and(field("version", Long.class).eq(expectedVersion)).execute();
        return updated == 0 ? Optional.empty() : findById(customer.getOrganizationId(), customer.getId());
    }

    @Override
    public Optional<Customer> updateStatus(Long organizationId, Long id, boolean active, Long expectedVersion) {
        OffsetDateTime now = OffsetDateTime.now();
        int customerUpdated = dsl.update(CUSTOMERS)
                .set(field("updated_at", OffsetDateTime.class), now)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("party_id", Long.class).eq(id))
                .and(field("version", Long.class).eq(expectedVersion))
                .and(field("party_id", Long.class).in(dsl.select(field("id", Long.class)).from(PARTIES)
                        .where(field("organization_id", Long.class).eq(organizationId))
                        .and(field("party_type", String.class).eq("CUSTOMER"))))
                .execute();
        if (customerUpdated == 0) return Optional.empty();
        int partyUpdated = dsl.update(PARTIES).set(field("is_active", Boolean.class), active)
                .set(field("updated_at", OffsetDateTime.class), now)
                .set(field("updated_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("party_type", String.class).eq("CUSTOMER"))
                .execute();
        return partyUpdated == 0 ? Optional.empty() : findById(organizationId, id);
    }

    @Override
    public CustomerGroup createGroup(CustomerGroup group) {
        Record record = dsl.insertInto(GROUPS)
                .set(field("organization_id", Long.class), group.organizationId())
                .set(field("name", String.class), group.name())
                .set(field("price_list_id", Long.class), group.priceListId())
                .set(field("discount_percent", BigDecimal.class), group.discountPercent())
                .set(field("created_at", OffsetDateTime.class), group.createdAt())
                .set(field("updated_at", OffsetDateTime.class), group.updatedAt())
                .set(field("created_by", Long.class), group.createdBy())
                .set(field("updated_by", Long.class), group.updatedBy())
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class)).fetchOne();
        if (record == null) throw new IllegalStateException("Customer group was not created");
        return findGroup(group.organizationId(), record.get(field("id", Long.class))).orElseThrow();
    }

    @Override
    public Optional<CustomerGroup> findGroup(Long organizationId, Long id) {
        return dsl.selectFrom(GROUPS).where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id)).fetchOptional(this::mapGroup);
    }

    @Override
    public List<CustomerGroup> findGroups(Long organizationId, int limit, int offset) {
        return dsl.selectFrom(GROUPS).where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("id", Long.class).desc()).limit(limit).offset(offset).fetch(this::mapGroup);
    }

    @Override
    public long countGroups(Long organizationId) {
        Long count = dsl.selectCount().from(GROUPS).where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)).fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public boolean groupNameExists(Long organizationId, String name, Long excludingId) {
        Condition condition = field("organization_id", Long.class).eq(organizationId).and(field("name", String.class).eq(name));
        if (excludingId != null) condition = condition.and(field("id", Long.class).ne(excludingId));
        return dsl.fetchExists(dsl.selectOne().from(GROUPS).where(condition));
    }

    @Override
    public Optional<CustomerGroup> updateGroup(CustomerGroup group, Long expectedVersion) {
        int updated = dsl.update(GROUPS).set(field("name", String.class), group.name())
                .set(field("price_list_id", Long.class), group.priceListId())
                .set(field("discount_percent", BigDecimal.class), group.discountPercent())
                .set(field("updated_at", OffsetDateTime.class), group.updatedAt())
                .set(field("updated_by", Long.class), group.updatedBy())
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("id", Long.class).eq(group.id()))
                .and(field("organization_id", Long.class).eq(group.organizationId()))
                .and(field("version", Long.class).eq(expectedVersion)).execute();
        return updated == 0 ? Optional.empty() : findGroup(group.organizationId(), group.id());
    }

    @Override
    public CustomerAddress createAddress(Long organizationId, CustomerAddress address) {
        if (address.isDefault()) clearDefaultAddresses(organizationId, address.customerId(), null);
        Record record = dsl.insertInto(ADDRESSES)
                .set(field("party_id", Long.class), address.customerId())
                .set(field("address_type", String.class), address.addressType())
                .set(field("line1", String.class), address.line1())
                .set(field("line2", String.class), address.line2())
                .set(field("city", String.class), address.city())
                .set(field("state", String.class), address.state())
                .set(field("state_code", String.class), address.stateCode())
                .set(field("postal_code", String.class), address.postalCode())
                .set(field("country_code", String.class), address.countryCode())
                .set(field("country", String.class), address.country())
                .set(field("is_default", Boolean.class), address.isDefault())
                .set(field("created_at", OffsetDateTime.class), address.createdAt())
                .set(field("updated_at", OffsetDateTime.class), address.updatedAt())
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class)).fetchOne();
        if (record == null) throw new IllegalStateException("Address was not created");
        return findAddressById(address.customerId(), record.get(field("id", Long.class))).orElseThrow();
    }

    @Override
    public Optional<CustomerAddress> findAddress(Long organizationId, Long customerId, Long addressId) {
        // party_addresses and parties share created_at/updated_at column names, so the
        // projection lists the address columns explicitly (aliased to their plain names)
        // instead of `select *`; otherwise jOOQ resolves the duplicates to the first match.
        return dsl.select(addressColumns()).from(ADDRESSES).join(PARTIES).on(field("party_addresses.party_id", Long.class).eq(field("parties.id", Long.class)))
                .where(field("party_addresses.id", Long.class).eq(addressId))
                .and(field("party_addresses.party_id", Long.class).eq(customerId))
                .and(field("parties.organization_id", Long.class).eq(organizationId))
                .fetchOptional(this::mapAddress);
    }

    @Override
    public List<CustomerAddress> findAddresses(Long organizationId, Long customerId) {
        return dsl.select(addressColumns()).from(ADDRESSES).join(PARTIES).on(field("party_addresses.party_id", Long.class).eq(field("parties.id", Long.class)))
                .where(field("party_addresses.party_id", Long.class).eq(customerId))
                .and(field("parties.organization_id", Long.class).eq(organizationId))
                .orderBy(field("party_addresses.id", Long.class).asc()).fetch(this::mapAddress);
    }

    private static List<Field<?>> addressColumns() {
        return List.of(
                field("party_addresses.id", Long.class).as("id"),
                field("party_addresses.party_id", Long.class).as("party_id"),
                field("party_addresses.address_type", String.class).as("address_type"),
                field("party_addresses.line1", String.class).as("line1"),
                field("party_addresses.line2", String.class).as("line2"),
                field("party_addresses.city", String.class).as("city"),
                field("party_addresses.state", String.class).as("state"),
                field("party_addresses.state_code", String.class).as("state_code"),
                field("party_addresses.postal_code", String.class).as("postal_code"),
                field("party_addresses.country_code", String.class).as("country_code"),
                field("party_addresses.country", String.class).as("country"),
                field("party_addresses.is_default", Boolean.class).as("is_default"),
                field("party_addresses.version", Long.class).as("version"),
                field("party_addresses.created_at", OffsetDateTime.class).as("created_at"),
                field("party_addresses.updated_at", OffsetDateTime.class).as("updated_at"));
    }

    @Override
    public boolean deleteAddress(Long organizationId, Long customerId, Long addressId, Long expectedVersion) {
        return dsl.deleteFrom(ADDRESSES)
                .where(field("id", Long.class).eq(addressId))
                .and(field("party_id", Long.class).eq(customerId))
                .and(field("version", Long.class).eq(expectedVersion))
                .and(field("party_id", Long.class).in(dsl.select(field("id", Long.class)).from(PARTIES)
                        .where(field("organization_id", Long.class).eq(organizationId))))
                .execute() == 1;
    }

    @Override
    public Optional<CustomerAddress> updateAddress(Long organizationId, CustomerAddress address, Long expectedVersion) {
        if (address.isDefault()) clearDefaultAddresses(organizationId, address.customerId(), address.id());
        int updated = dsl.update(ADDRESSES).set(field("address_type", String.class), address.addressType())
                .set(field("line1", String.class), address.line1()).set(field("line2", String.class), address.line2())
                .set(field("city", String.class), address.city()).set(field("state", String.class), address.state())
                .set(field("state_code", String.class), address.stateCode()).set(field("postal_code", String.class), address.postalCode())
                .set(field("country_code", String.class), address.countryCode()).set(field("country", String.class), address.country())
                .set(field("is_default", Boolean.class), address.isDefault())
                .set(field("updated_at", OffsetDateTime.class), address.updatedAt())
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("id", Long.class).eq(address.id())).and(field("party_id", Long.class).eq(address.customerId()))
                .and(field("version", Long.class).eq(expectedVersion)).execute();
        return updated == 0 ? Optional.empty() : findAddressById(address.customerId(), address.id());
    }

    @Override
    public boolean clearDefaultAddresses(Long organizationId, Long customerId, Long excludingId) {
        var query = dsl.update(ADDRESSES).set(field("is_default", Boolean.class), false)
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .where(field("party_id", Long.class).eq(customerId)).and(field("is_default", Boolean.class).eq(true))
                .and(field("party_id", Long.class).in(dsl.select(field("id", Long.class)).from(PARTIES)
                        .where(field("organization_id", Long.class).eq(organizationId))));
        if (excludingId != null) query = query.and(field("id", Long.class).ne(excludingId));
        query.execute();
        return true;
    }

    private Optional<CustomerAddress> findAddressById(Long customerId, Long addressId) {
        return dsl.selectFrom(ADDRESSES).where(field("party_id", Long.class).eq(customerId))
                .and(field("id", Long.class).eq(addressId)).fetchOptional(this::mapAddress);
    }

    private Condition customerCondition(Long organizationId, String search, Boolean active) {
        Condition condition = JooqConditions.organizationScope(field("parties.organization_id", Long.class), organizationId)
                .and(field("parties.party_type", String.class).eq("CUSTOMER"));
        if (active != null) condition = condition.and(field("parties.is_active", Boolean.class).eq(active));
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            condition = condition.and(field("parties.code", String.class).likeIgnoreCase(pattern)
                    .or(field("parties.display_name", String.class).likeIgnoreCase(pattern))
                    .or(field("parties.phone", String.class).likeIgnoreCase(pattern))
                    .or(field("parties.email", String.class).likeIgnoreCase(pattern)));
        }
        return condition;
    }

    private Customer mapCustomer(Record record) {
        // findById/findAll project explicitly aliased columns (see customerColumns), so
        // every lookup below resolves to exactly one row field even though the query
        // spans parties and customers.
        Long id = record.get(field("id", Long.class));
        List<CustomerAddress> addresses = dsl.selectFrom(ADDRESSES).where(field("party_id", Long.class).eq(id))
                .orderBy(field("id", Long.class).asc()).fetch(this::mapAddress);
        return new Customer(id, record.get(field("organization_id", Long.class)), record.get(field("code", String.class)),
                record.get(field("legal_name", String.class)), record.get(field("display_name", String.class)),
                record.get(field("tax_number", String.class)),
                // Rows written before encryption carry raw plaintext; decrypt() passes
                // anything that is not a valid AES-GCM envelope through unchanged.
                piiCryptoService.decrypt(record.get(field("phone", String.class))),
                piiCryptoService.decrypt(record.get(field("email", String.class))),
                record.get(field("customer_group_id", Long.class)),
                record.get(field("credit_limit", BigDecimal.class)), record.get(field("credit_days", Integer.class)),
                record.get(field("customer_type", String.class)),
                Boolean.TRUE.equals(record.get(field("bill_wise_enabled", Boolean.class))),
                record.get(field("route_code", String.class)),
                Boolean.TRUE.equals(record.get(field("ecommerce_flag", Boolean.class))),
                Boolean.TRUE.equals(record.get(field("is_active", Boolean.class))), record.get(field("version", Long.class)),
                record.get(field("created_at", OffsetDateTime.class)), record.get(field("updated_at", OffsetDateTime.class)),
                record.get(field("created_by", Long.class)), record.get(field("updated_by", Long.class)), addresses);
    }

    private CustomerGroup mapGroup(Record record) {
        return new CustomerGroup(record.get(field("id", Long.class)), record.get(field("organization_id", Long.class)),
                record.get(field("name", String.class)), record.get(field("price_list_id", Long.class)),
                record.get(field("discount_percent", BigDecimal.class)), record.get(field("version", Long.class)),
                record.get(field("created_at", OffsetDateTime.class)), record.get(field("updated_at", OffsetDateTime.class)),
                record.get(field("created_by", Long.class)), record.get(field("updated_by", Long.class)));
    }

    private CustomerAddress mapAddress(Record record) {
        return new CustomerAddress(record.get(field("id", Long.class)), record.get(field("party_id", Long.class)),
                record.get(field("address_type", String.class)), record.get(field("line1", String.class)),
                record.get(field("line2", String.class)), record.get(field("city", String.class)), record.get(field("state", String.class)),
                record.get(field("state_code", String.class)), record.get(field("postal_code", String.class)),
                record.get(field("country_code", String.class)), record.get(field("country", String.class)),
                Boolean.TRUE.equals(record.get(field("is_default", Boolean.class))),
                record.get(field("version", Long.class)), record.get(field("created_at", OffsetDateTime.class)),
                record.get(field("updated_at", OffsetDateTime.class)));
    }
}
