package com.ruledbooks.erp.brand.infrastructure.persistence.jooq;

import com.ruledbooks.erp.brand.domain.exception.BrandExceptions;
import com.ruledbooks.erp.brand.domain.model.Brand;
import com.ruledbooks.erp.brand.domain.repository.BrandRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqBrandRepository implements BrandRepository {
    private final DSLContext dsl;
    public JooqBrandRepository(DSLContext dsl){this.dsl=dsl;}
    public Optional<Brand> findByIdAndOrganizationId(Long id, Long org){return dsl.selectFrom(table("brands")).where(field("id",Long.class).eq(id)).and(field("organization_id",Long.class).eq(org)).fetchOptional().map(this::map);}
    public List<Brand> findAllByOrganizationId(Long org,int limit,int offset,String search){return dsl.selectFrom(table("brands")).where(filter(org,search)).orderBy(field("id",Long.class).desc()).limit(limit).offset(offset).fetch().map(this::map);}
    public long countByOrganizationId(Long org,String search){Long c=dsl.selectCount().from(table("brands")).where(filter(org,search)).fetchOne(0,Long.class);return c==null?0:c;}
    public boolean existsByNameAndOrganizationId(String name,Long org){return dsl.fetchExists(dsl.selectFrom(table("brands")).where(field("organization_id",Long.class).eq(org)).and(field("name",String.class).eq(name)));}
    public Brand create(Brand b){try{Record r=dsl.insertInto(table("brands")).set(field("organization_id"),b.getOrganizationId()).set(field("name"),b.getName()).set(field("is_active"),b.isActive()).set(field("version"),b.getVersion()).set(field("created_at"),b.getCreatedAt()).set(field("updated_at"),b.getUpdatedAt()).returning(field("id",Long.class)).fetchOne();if(r==null)throw new IllegalStateException("Brand insert returned no row");return new Brand(r.get("id",Long.class),b.getOrganizationId(),b.getName(),b.isActive(),b.getVersion(),b.getCreatedAt(),b.getUpdatedAt());}catch(DataAccessException ex){if(unique(ex))throw new BrandExceptions.AlreadyExists(b.getName());throw ex;}}
    public Optional<Brand> update(Brand b,Long expected){int n=dsl.update(table("brands")).set(field("name"),b.getName()).set(field("is_active"),b.isActive()).set(field("version"),field("version",Long.class).add(1L)).set(field("updated_at"),b.getUpdatedAt()).where(field("id",Long.class).eq(b.getId())).and(field("organization_id",Long.class).eq(b.getOrganizationId())).and(field("version",Long.class).eq(expected)).execute();return n==1?findByIdAndOrganizationId(b.getId(),b.getOrganizationId()):Optional.empty();}
    private Condition filter(Long org,String search){Condition c=field("organization_id",Long.class).eq(org);if(search!=null&&!search.isBlank())c=c.and(field("name",String.class).lower().like("%"+search.trim().toLowerCase()+"%"));return c;}
    private boolean unique(DataAccessException e){Throwable t=e;while(t!=null&&!(t instanceof SQLException))t=t.getCause();return t instanceof SQLException s&&"23505".equals(s.getSQLState());}
    private Brand map(Record r){return new Brand(r.get("id",Long.class),r.get("organization_id",Long.class),r.get("name",String.class),r.get("is_active",Boolean.class),r.get("version",Long.class),r.get("created_at",OffsetDateTime.class),r.get("updated_at",OffsetDateTime.class));}
}
