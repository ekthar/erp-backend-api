package com.none.erp.register.domain.repository;

import com.none.erp.register.domain.model.Register;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;

import java.util.List;
import java.util.Optional;

public interface RegisterRepository {
    Optional<Register> findByIdAndStoreId(Long id, Long storeId);
    Optional<Register> findByCodeAndStoreId(String code, Long storeId);
    ResponseDto.PageResult<Register> findAllByStoreId(Long organizationId, Long storeId, String search, int limit, int offset, DataScopeEvaluator.ScopeType evaluatedScope);
    long countByStoreId(Long storeId);
    Register save(Register register);
    boolean existsByCodeAndStoreId(String code, Long storeId);
    boolean deleteByIdAndStoreId(Long id, Long storeId);
    Optional<Register> findByIdAndStoreIdOrgId(Long id, Long storeId, Long organizationId);
}