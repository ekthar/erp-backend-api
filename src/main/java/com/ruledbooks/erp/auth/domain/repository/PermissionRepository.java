package com.ruledbooks.erp.auth.domain.repository;

import com.ruledbooks.erp.auth.domain.model.Permission;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface PermissionRepository {

    Permission save(Permission permission);

    Optional<Permission> findById(Long id);

    Optional<Permission> findByCode(String code);

    List<Permission> findAll();

    List<Permission> findByModule(String module);

    List<String> findPermissionCodesByUserId(Long userId);

    List<Permission> findPermissionsByRoleId(Long roleId);

    void assignPermissionsToRole(Long roleId, Set<Long> permissionIds);

    void revokeAllPermissionsFromRole(Long roleId);

    List<String> findPermissionCodesByOrgIdAndUserId(Long orgId, Long userId);
}