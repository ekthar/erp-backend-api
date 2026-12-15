package com.none.erp.address.infrastructure.persistence.jooq;

import com.none.erp.address.domain.model.Address;
import com.none.erp.address.domain.repository.AddressRepository;
import com.none.erp.shared.application.dto.ResponseDto;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqAddressRepository implements AddressRepository {

    private final DSLContext dsl;

    public JooqAddressRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<Address> findById(Long id, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }
        return dsl.selectFrom(table("addresses"))
                .where(condition)
                .fetchOptional()
                .map(this::mapRecordToAddress);
    }

    @Override
    public ResponseDto.PageResult<Address> findAll(Long organizationId, String search, int limit, int offset) {
        Condition condition = DSL.noCondition();

        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }
        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("street", String.class).likeIgnoreCase(searchPattern)
                            .or(field("city", String.class).likeIgnoreCase(searchPattern))
                            .or(field("state", String.class).likeIgnoreCase(searchPattern))
                            .or(field("postal_code", String.class).likeIgnoreCase(searchPattern))
                            .or(field("country", String.class).likeIgnoreCase(searchPattern))
            );
        }

        List<Address> content = dsl.selectFrom(table("addresses"))
                .where(condition)
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToAddress);

        long totalElements = dsl.fetchCount(
                dsl.select(field("id")).from(table("addresses")).where(condition)
        );

        return new ResponseDto.PageResult<>(content, totalElements);
    }

    @Override
    public long count() {
        Long count = dsl.selectCount()
                .from(table("addresses"))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public Address save(Address address) {
        if (address.getId() == null) {
            Long generatedId = dsl.insertInto(table("addresses"))
                    .set(field("organization_id"), address.getOrganizationId())
                    .set(field("store_id"), address.getStoreId())
                    .set(field("created_by"), address.getCreatedBy())
                    .set(field("updated_by"), address.getUpdatedBy())
                    .set(field("street"), address.getStreet())
                    .set(field("city"), address.getCity())
                    .set(field("state"), address.getState())
                    .set(field("country"), address.getCountry())
                    .set(field("postal_code"), address.getPostalCode())
                    .set(field("is_default"), address.isDefault())
                    .set(field("created_at"), address.getCreatedAt())
                    .set(field("updated_at"), address.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOptional()
                    .orElseThrow(() -> new IllegalStateException("Address insert did not return the generated id"))
                    .get("id", Long.class);

            return new Address(
                    generatedId,
                    address.getOrganizationId(),
                    address.getStoreId(),
                    address.getCreatedBy(),
                    address.getUpdatedBy(),
                    address.getStreet(),
                    address.getCity(),
                    address.getState(),
                    address.getCountry(),
                    address.getPostalCode(),
                    address.isDefault(),
                    address.getCreatedAt(),
                    address.getUpdatedAt()
            );
        } else {
            dsl.update(table("addresses"))
                    .set(field("organization_id"), address.getOrganizationId())
                    .set(field("store_id"), address.getStoreId())
                    .set(field("created_by"), address.getCreatedBy())
                    .set(field("updated_by"), address.getUpdatedBy())
                    .set(field("street"), address.getStreet())
                    .set(field("city"), address.getCity())
                    .set(field("state"), address.getState())
                    .set(field("country"), address.getCountry())
                    .set(field("postal_code"), address.getPostalCode())
                    .set(field("is_default"), address.isDefault())
                    .set(field("updated_at"), address.getUpdatedAt())
                    .where(field("id", Long.class).eq(address.getId()))
                    .execute();
            return address;
        }
    }

    @Override
    public boolean deleteById(Long id) {
        return dsl.deleteFrom(table("addresses"))
                .where(field("id", Long.class).eq(id))
                .execute() > 0;
    }

    @Override
    public boolean deleteByIdAndOrganizationId(Long id, Long organizationId) {
        if (organizationId == null) {
            return false;
        }
        return dsl.deleteFrom(table("addresses"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .execute() > 0;
    }

    private Address mapRecordToAddress(Record r) {
        return new Address(
                r.get("id", Long.class),
                r.get("organization_id", Long.class),
                r.get("store_id", Long.class),
                r.get("created_by", Long.class),
                r.get("updated_by", Long.class),
                r.get("street", String.class),
                r.get("city", String.class),
                r.get("state", String.class),
                r.get("country", String.class),
                r.get("postal_code", String.class),
                r.get("is_default", Boolean.class),
                r.get("created_at", OffsetDateTime.class),
                r.get("updated_at", OffsetDateTime.class)
        );
    }
}