package com.ruledbooks.erp.address.infrastructure.persistence.jooq;

import com.ruledbooks.erp.address.domain.model.Address;
import com.ruledbooks.erp.address.domain.repository.AddressRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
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
    public Optional<Address> findById(Long id) {
        return dsl.selectFrom(table("addresses"))
                .where(field("id", Long.class).eq(id))
                .fetchOptional()
                .map(this::mapRecordToAddress);
    }

    @Override
    public List<Address> findAll(int limit, int offset) {
        return dsl.selectFrom(table("addresses"))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToAddress);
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
                    .set(field("street"), address.getStreet())
                    .set(field("city"), address.getCity())
                    .set(field("state"), address.getState())
                    .set(field("country"), address.getCountry())
                    .set(field("postal_code"), address.getPostalCode())
                    .set(field("is_default"), address.isDefault())
                    .set(field("created_at"), address.getCreatedAt())
                    .set(field("updated_at"), address.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne()
                    .get("id", Long.class);

            return new Address(
                    generatedId,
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

    private Address mapRecordToAddress(Record r) {
        return new Address(
                r.get("id", Long.class),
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