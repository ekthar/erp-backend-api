package com.ruledbooks.erp.user.domain.repository;

import com.ruledbooks.erp.user.domain.model.User;

import java.util.List;
import java.util.Optional;

public interface UserRepository {
    Optional<User> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<User> findByUsernameAndOrganizationId(String username, Long organizationId);
    Optional<User> findByEmailAndOrganizationId(String email, Long organizationId);
    List<User> findAllByOrganizationId(Long organizationId, int limit, int offset);
    long countByOrganizationId(Long organizationId);
    boolean existsByUsernameAndOrganizationId(String username, Long organizationId);
    boolean existsByEmailAndOrganizationId(String email, Long organizationId);
    User save(User user);
    boolean deleteByIdAndOrganizationId(Long id, Long organizationId);
}