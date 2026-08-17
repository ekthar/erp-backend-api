-- 1. Permissions Master List (System defined)
CREATE TABLE permissions (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(100) NOT NULL UNIQUE, -- e.g., 'auth:force-logout', 'inventory:view', 'invoice:create'
    module VARCHAR(50) NOT NULL,       -- e.g., 'AUTH', 'INVENTORY', 'FINANCE'
    description VARCHAR(255)
);

-- 2. Role <-> Permission mapping table
CREATE TABLE role_permissions (
    role_id BIGINT NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id BIGINT NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);