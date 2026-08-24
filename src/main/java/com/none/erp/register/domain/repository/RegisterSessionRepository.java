package com.none.erp.register.domain.repository;

import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Optional;

public interface RegisterSessionRepository {
    Optional<RegisterSession> findByIdAndStoreId(Long id, Long storeId);
    ResponseDto.PageResult<RegisterSession> findAllByStoreId(Long organizationId, Long storeId, String search, int limit, int offset, DataScopeEvaluator.ScopeType evaluatedScope);
    long countByStoreId(Long storeId);
    RegisterSession save(RegisterSession session);
    Long sessionExists(@NotNull Long registerId, Long storeId);
    Long findByOpenedUser(@NotNull Long openedById, Long storeId, Long organizationId);
}