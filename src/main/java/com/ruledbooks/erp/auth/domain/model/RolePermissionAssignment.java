package com.ruledbooks.erp.auth.domain.model;

import java.util.Set;

public class RolePermissionAssignment {

    private Long roleId;
    private Set<Long> permissionIds;

    public RolePermissionAssignment() {
    }

    public RolePermissionAssignment(Long roleId, Set<Long> permissionIds) {
        this.roleId = roleId;
        this.permissionIds = permissionIds;
    }

    public Long getRoleId() {
        return roleId;
    }

    public void setRoleId(Long roleId) {
        this.roleId = roleId;
    }

    public Set<Long> getPermissionIds() {
        return permissionIds;
    }

    public void setPermissionIds(Set<Long> permissionIds) {
        this.permissionIds = permissionIds;
    }
}