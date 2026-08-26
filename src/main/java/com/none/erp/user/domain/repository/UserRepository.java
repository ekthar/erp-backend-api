package com.none.erp.user.domain.repository;

import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import com.none.erp.user.domain.model.User;

import java.util.List;
import java.util.Optional;

public interface UserRepository {
    Optional<User> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<User> findByUsernameAndOrganizationId(String username, Long organizationId);
    Optional<User> findByEmailAndOrganizationId(String email, Long organizationId);
    ResponseDto.PageResult<User> findAllByOrganizationId(Long organizationId, String search, int limit, int offset, DataScopeEvaluator.ScopeType evaluatedScope);
    long countByOrganizationId(Long organizationId);
    boolean existsByUsernameAndOrganizationId(String username, Long organizationId);
    boolean existsByEmailAndOrganizationId(String email, Long organizationId);
    User save(User user);
    boolean deleteByIdAndOrganizationId(Long id, Long organizationId);
}