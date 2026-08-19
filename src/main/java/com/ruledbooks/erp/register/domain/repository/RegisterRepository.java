package com.ruledbooks.erp.register.domain.repository;

import com.ruledbooks.erp.register.domain.model.Register;

import java.util.List;
import java.util.Optional;

public interface RegisterRepository {
    Optional<Register> findByIdAndStoreId(Long id, Long storeId);
    Optional<Register> findByCodeAndStoreId(String code, Long storeId);
    List<Register> findAllByStoreId(Long storeId, int limit, int offset);
    long countByStoreId(Long storeId);
    Register save(Register register);
    boolean existsByCodeAndStoreId(String code, Long storeId);
    boolean deleteByIdAndStoreId(Long id, Long storeId);
}