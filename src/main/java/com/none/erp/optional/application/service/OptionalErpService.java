package com.none.erp.optional.application.service;

import com.none.erp.optional.application.dto.OptionalErpDto;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Locale;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Service
public class OptionalErpService {
    private final DSLContext dsl;
    public OptionalErpService(DSLContext dsl) { this.dsl = dsl; }

    @Transactional
    public OptionalErpDto.ServiceJobResponse createJob(OptionalErpDto.CreateServiceJobRequest request) {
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
        if (id == null) throw new IllegalStateException("Service job was not created");
        return job(load("service_jobs", id, org));
    }

    @Transactional
    public OptionalErpDto.ServiceJobResponse setJobStatus(Long id, OptionalErpDto.StatusRequest request) {
        Long org = requiredOrg();
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!status.matches("OPEN|IN_PROGRESS|READY|CLOSED|CANCELLED")) throw new IllegalArgumentException("Invalid service job status");
        Record row = dsl.update(table("service_jobs")).set(field("status", String.class), status)
                .set(field("closed_at"), "CLOSED".equals(status) ? OffsetDateTime.now() : null)
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("id", Long.class).eq(id)).and(field("organization_id", Long.class).eq(org))
                .returning().fetchOne();
        if (row == null) throw new IllegalArgumentException("Service job was not found");
        return job(row);
    }

    @Transactional
    public OptionalErpDto.RestaurantTableResponse createTable(OptionalErpDto.CreateRestaurantTableRequest request) {
        Long org = requiredOrg();
        Record row = dsl.insertInto(table("restaurant_tables"))
                .set(field("organization_id", Long.class), org).set(field("store_id", Long.class), request.storeId())
                .set(field("table_code", String.class), request.tableCode().trim())
                .set(field("capacity", Integer.class), request.capacity())
                .returning().fetchOne();
        if (row == null) throw new IllegalStateException("Restaurant table was not created");
        return restaurantTable(row);
    }

    @Transactional
    public OptionalErpDto.RestaurantOrderResponse createOrder(OptionalErpDto.CreateRestaurantOrderRequest request) {
        Long org = requiredOrg();
        if (request.tableId() != null && !dsl.fetchExists(selectOne().from(table("restaurant_tables"))
                .where(field("id", Long.class).eq(request.tableId())).and(field("organization_id", Long.class).eq(org)))) {
            throw new IllegalArgumentException("Restaurant table does not belong to the organization");
        }
        String orderNo = "RO-" + System.currentTimeMillis();
        // Derive store_id from the table when possible — restaurant_tables is owned by optional (allowed).
        // Do NOT query cross-module registers/register_sessions; V509 makes those columns nullable.
        Long storeId = null;
        if (request.tableId() != null) {
            try {
                Record t = dsl.select(field("store_id", Long.class)).from(table("restaurant_tables"))
                        .where(field("id", Long.class).eq(request.tableId())).fetchOne();
                if (t != null) storeId = t.get("store_id", Long.class);
            } catch (Exception ignored) { storeId = null; }
        }
        OffsetDateTime now = OffsetDateTime.now();
        Record row = dsl.insertInto(table("restaurant_orders"))
                .set(field("organization_id", Long.class), org)
                .set(field("store_id", Long.class), storeId)
                .set(field("table_id", Long.class), request.tableId())
                .set(field("order_no", String.class), orderNo)
                .set(field("token_no", String.class), orderNo)
                .set(field("total", BigDecimal.class), request.total())
                .set(field("opened_at", OffsetDateTime.class), now)
                .set(field("created_by", Long.class), currentUser())
                .returning().fetchOne();
        if (row == null) throw new IllegalStateException("Restaurant order was not created");
        if (request.tableId() != null) dsl.update(table("restaurant_tables"))
                .set(field("status", String.class), "OCCUPIED").where(field("id", Long.class).eq(request.tableId()))
                .and(field("organization_id", Long.class).eq(org)).execute();
        return restaurantOrder(row);
    }

    @Transactional
    public OptionalErpDto.RestaurantOrderResponse setOrderStatus(Long id, OptionalErpDto.StatusRequest request) {
        Long org = requiredOrg();
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!status.matches("OPEN|SENT|PREPARING|READY|SERVED|CLOSED|CANCELLED")) throw new IllegalArgumentException("Invalid restaurant order status");
        Record row = dsl.update(table("restaurant_orders")).set(field("status", String.class), status)
                .set(field("updated_at"), OffsetDateTime.now()).where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(org)).returning().fetchOne();
        if (row == null) throw new IllegalArgumentException("Restaurant order was not found");
        if ("CLOSED".equals(status) || "CANCELLED".equals(status)) {
            dsl.update(table("restaurant_tables")).set(field("status", String.class), "AVAILABLE")
                    .where(field("id", Long.class).eq(row.get("table_id", Long.class)))
                    .and(field("organization_id", Long.class).eq(org)).execute();
        }
        return restaurantOrder(row);
    }

    @Transactional
    public OptionalErpDto.AttendanceResponse recordAttendance(OptionalErpDto.AttendanceRequest request) {
        Long org = requiredOrg();
        Record row = dsl.insertInto(table("employee_attendance"))
                .set(field("organization_id", Long.class), org).set(field("employee_id", Long.class), request.employeeId())
                .set(field("attendance_date", LocalDate.class), request.attendanceDate())
                .set(field("status", String.class), request.status().trim().toUpperCase(Locale.ROOT))
                .set(field("check_in", OffsetDateTime.class), request.checkIn()).set(field("check_out", OffsetDateTime.class), request.checkOut())
                .set(field("notes", String.class), request.notes()).set(field("created_by", Long.class), currentUser())
                .set(field("updated_by", Long.class), currentUser()).returning().fetchOne();
        if (row == null) throw new IllegalStateException("Attendance was not recorded");
        return attendance(row);
    }

    @Transactional
    public OptionalErpDto.SalaryRunResponse createSalaryRun(OptionalErpDto.SalaryRunRequest request) {
        Long org = requiredOrg();
        if (request.periodEnd().isBefore(request.periodStart())) throw new IllegalArgumentException("Salary period is invalid");
        Record row = dsl.insertInto(table("salary_runs"))
                .set(field("organization_id", Long.class), org).set(field("period_start", LocalDate.class), request.periodStart())
                .set(field("period_end", LocalDate.class), request.periodEnd()).set(field("total_amount", BigDecimal.class), request.totalAmount())
                .set(field("created_by", Long.class), currentUser()).returning().fetchOne();
        if (row == null) throw new IllegalStateException("Salary run was not created");
        return salary(row);
    }

    @Transactional
    public OptionalErpDto.SalaryRunResponse approveSalaryRun(Long id) {
        Long org = requiredOrg();
        Record row = dsl.update(table("salary_runs")).set(field("status", String.class), "APPROVED")
                .set(field("approved_by", Long.class), currentUser()).set(field("updated_at"), OffsetDateTime.now())
                .where(field("id", Long.class).eq(id)).and(field("organization_id", Long.class).eq(org))
                .and(field("status", String.class).eq("DRAFT")).returning().fetchOne();
        if (row == null) throw new IllegalArgumentException("Draft salary run was not found");
        return salary(row);
    }

    private Record load(String name, Long id, Long org) {
        return dsl.select().from(table(name)).where(field("id", Long.class).eq(id)).and(field("organization_id", Long.class).eq(org)).fetchOne();
    }
    private Long requiredOrg() { Long id = CurrentUserContext.getCurrentOrganizationId().orElse(null); if (id == null) throw new MissingOrganizationContextException(); return id; }
    private Long currentUser() { return CurrentUserContext.getCurrentUserId().orElse(null); }
    private OptionalErpDto.ServiceJobResponse job(Record r) { return new OptionalErpDto.ServiceJobResponse(r.get("id", Long.class),r.get("organization_id", Long.class),r.get("job_no", String.class),r.get("customer_id", Long.class),r.get("status", String.class),r.get("description", String.class),r.get("opened_at", OffsetDateTime.class),r.get("closed_at", OffsetDateTime.class)); }
    private OptionalErpDto.RestaurantTableResponse restaurantTable(Record r) { return new OptionalErpDto.RestaurantTableResponse(r.get("id", Long.class),r.get("organization_id", Long.class),r.get("table_code", String.class),r.get("store_id", Long.class),r.get("capacity", Integer.class),r.get("status", String.class)); }
    private OptionalErpDto.RestaurantOrderResponse restaurantOrder(Record r) { return new OptionalErpDto.RestaurantOrderResponse(r.get("id", Long.class),r.get("organization_id", Long.class),r.get("table_id", Long.class),r.get("order_no", String.class),r.get("status", String.class),r.get("total", BigDecimal.class)); }
    private OptionalErpDto.AttendanceResponse attendance(Record r) { return new OptionalErpDto.AttendanceResponse(r.get("id", Long.class),r.get("organization_id", Long.class),r.get("employee_id", Long.class),r.get("attendance_date", LocalDate.class),r.get("status", String.class),r.get("check_in", OffsetDateTime.class),r.get("check_out", OffsetDateTime.class),r.get("notes", String.class)); }
    private OptionalErpDto.SalaryRunResponse salary(Record r) { return new OptionalErpDto.SalaryRunResponse(r.get("id", Long.class),r.get("organization_id", Long.class),r.get("period_start", LocalDate.class),r.get("period_end", LocalDate.class),r.get("status", String.class),r.get("total_amount", BigDecimal.class)); }
}
