package com.none.erp.task.domain.repository;

import com.none.erp.task.domain.model.NotificationTask;

import java.util.List;
import java.util.Optional;

public interface TaskRepository {

    NotificationTask create(NotificationTask task);

    Optional<NotificationTask> findById(Long organizationId, Long id);

    List<NotificationTask> findAll(Long organizationId, Long assigneeUserId, String status,
                                   int limit, int offset);

    long count(Long organizationId, Long assigneeUserId, String status);

    long countByStatus(Long organizationId, String status);

    Optional<NotificationTask> markDone(Long organizationId, Long id);
}
