package com.none.erp.task.infrastructure.persistence.jooq;

import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.task.domain.model.NotificationTask;
import com.none.erp.task.domain.repository.TaskRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqTaskRepository implements TaskRepository {

    private static final Table<Record> TASKS = table("notification_tasks");

    private final DSLContext dsl;

    public JooqTaskRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public NotificationTask create(NotificationTask task) {
        Record record = dsl.insertInto(TASKS)
                .set(field("organization_id", Long.class), task.organizationId())
                .set(field("event_type", String.class), task.eventType())
                .set(field("aggregate_id", Long.class), task.aggregateId())
                .set(field("title", String.class), task.title())
                .set(field("payload", String.class), task.payload())
                .set(field("assignee_user_id", Long.class), task.assigneeUserId())
                .set(field("channel", String.class), task.channel())
                .set(field("status", String.class), task.status())
                .set(field("notification_status", String.class), task.notificationStatus())
                .set(field("created_at", OffsetDateTime.class), task.createdAt())
                .set(field("completed_at", OffsetDateTime.class), task.completedAt())
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Task was not created");
        }
        return findById(task.organizationId(), record.get(field("id", Long.class)))
                .orElseThrow(() -> new IllegalStateException("Task was not reloaded"));
    }

    @Override
    public Optional<NotificationTask> findById(Long organizationId, Long id) {
        return dsl.selectFrom(TASKS)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::map);
    }

    @Override
    public List<NotificationTask> findAll(Long organizationId, Long assigneeUserId, String status,
                                          int limit, int offset) {
        return dsl.selectFrom(TASKS)
                .where(taskCondition(organizationId, assigneeUserId, status))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::map);
    }

    @Override
    public long count(Long organizationId, Long assigneeUserId, String status) {
        Long count = dsl.selectCount()
                .from(TASKS)
                .where(taskCondition(organizationId, assigneeUserId, status))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public long countByStatus(Long organizationId, String status) {
        Long count = dsl.selectCount()
                .from(TASKS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq(status))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public Optional<NotificationTask> markDone(Long organizationId, Long id) {
        int updated = dsl.update(TASKS)
                .set(field("status", String.class), "DONE")
                .set(field("completed_at", OffsetDateTime.class), OffsetDateTime.now())
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .and(field("status", String.class).eq("PENDING"))
                .execute();
        return updated == 0 ? Optional.empty() : findById(organizationId, id);
    }

    private Condition taskCondition(Long organizationId, Long assigneeUserId, String status) {
        Condition condition = JooqConditions.organizationScope(
                field("organization_id", Long.class), organizationId);
        if (assigneeUserId != null) {
            condition = condition.and(field("assignee_user_id", Long.class).eq(assigneeUserId));
        }
        if (status != null && !status.isBlank()) {
            condition = condition.and(field("status", String.class).eq(status.trim().toUpperCase()));
        }
        return condition;
    }

    private NotificationTask map(Record record) {
        return new NotificationTask(
                record.get(field("id", Long.class)),
                record.get(field("organization_id", Long.class)),
                record.get(field("event_type", String.class)),
                record.get(field("aggregate_id", Long.class)),
                record.get(field("title", String.class)),
                record.get(field("payload", String.class)),
                record.get(field("assignee_user_id", Long.class)),
                record.get(field("channel", String.class)),
                record.get(field("status", String.class)),
                record.get(field("notification_status", String.class)),
                record.get(field("created_at", OffsetDateTime.class)),
                record.get(field("completed_at", OffsetDateTime.class)));
    }
}
