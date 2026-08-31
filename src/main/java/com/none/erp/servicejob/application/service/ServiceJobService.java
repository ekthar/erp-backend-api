package com.none.erp.servicejob.application.service;

import com.none.erp.servicejob.application.dto.ServiceJobDto;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Locale;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Service
public class ServiceJobService {

    private final DSLContext dsl;

    public ServiceJobService(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Transactional
    public ServiceJobDto.ServiceJobResponse createJob(ServiceJobDto.CreateServiceJobRequest request) {
        Long org = requiredOrg();
        String jobNo = "JOB-" + System.currentTimeMillis();
        String desc = request.description().trim();
        OffsetDateTime now = OffsetDateTime.now();
        Long id = dsl.insertInto(table("service_jobs"))
                .set(field("organization_id", Long.class), org)
                .set(field("customer_id", Long.class), request.customerId())
                .set(field("job_no", String.class), jobNo)
                .set(field("description", String.class), desc)
                .set(field("complaint", String.class), desc)
                .set(field("opened_at", OffsetDateTime.class), now)
                .set(field("received_at", OffsetDateTime.class), now)
                .returning(field("id", Long.class)).fetchOne(field("id", Long.class));
        if (id == null) {
            throw new IllegalStateException("Service job was not created");
        }
        return job(load(id, org));
    }

    @Transactional
    public ServiceJobDto.ServiceJobResponse setJobStatus(Long id, ServiceJobDto.StatusRequest request) {
        Long org = requiredOrg();
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!status.matches("OPEN|IN_PROGRESS|READY|CLOSED|CANCELLED")) {
            throw new IllegalArgumentException("Invalid service job status");
        }
        Record row = dsl.update(table("service_jobs")).set(field("status", String.class), status)
                .set(field("closed_at"), "CLOSED".equals(status) ? OffsetDateTime.now() : null)
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("id", Long.class).eq(id)).and(field("organization_id", Long.class).eq(org))
                .returning().fetchOne();
        if (row == null) {
            throw new IllegalArgumentException("Service job was not found");
        }
        return job(row);
    }

    private Record load(Long id, Long org) {
        return dsl.select().from(table("service_jobs"))
                .where(field("id", Long.class).eq(id)).and(field("organization_id", Long.class).eq(org))
                .fetchOne();
    }

    private Long requiredOrg() {
        Long id = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        if (id == null) {
            throw new MissingOrganizationContextException();
        }
        return id;
    }

    private ServiceJobDto.ServiceJobResponse job(Record r) {
        return new ServiceJobDto.ServiceJobResponse(
                r.get("id", Long.class), r.get("organization_id", Long.class), r.get("job_no", String.class),
                r.get("customer_id", Long.class), r.get("status", String.class), r.get("description", String.class),
                r.get("opened_at", OffsetDateTime.class), r.get("closed_at", OffsetDateTime.class));
    }
}
