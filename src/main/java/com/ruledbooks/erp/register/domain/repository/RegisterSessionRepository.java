package com.ruledbooks.erp.register.domain.repository;

import com.ruledbooks.erp.register.domain.model.RegisterSession;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Optional;

public interface RegisterSessionRepository {
    Optional<RegisterSession> findByIdAndStoreId(Long id, Long storeId);
    List<RegisterSession> findAllByStoreId(Long storeId, int limit, int offset);
    long countByStoreId(Long storeId);
    RegisterSession save(RegisterSession session);

    Long sessionExists(@NotNull Long aLong, Long storeId);
//    long sessionExists(Long registerId, Long storeId);
}