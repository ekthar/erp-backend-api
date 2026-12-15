package com.none.erp.batch.domain.repository;

import com.none.erp.batch.domain.model.Batch;

import java.util.List;
import java.util.Optional;

public interface BatchRepository {

    boolean productExists(Long productId, Long organizationId);

    Optional<Batch> findById(Long id, Long organizationId);

    List<Batch> findByProductId(
            Long productId,
            Long organizationId,
            int limit,
            int offset
    );

    long countByProductId(Long productId, Long organizationId);

    List<Batch> findAllByOrganization(
            Long organizationId,
            int limit,
            int offset
    );

    long countByOrganization(Long organizationId);

    boolean existsByProductAndBatchNo(
            Long productId,
            Long organizationId,
            String batchNo
    );

    Batch create(Batch batch, Long organizationId);

    Optional<Batch> update(
            Batch batch,
            Long organizationId,
            Long expectedVersion
    );
}
