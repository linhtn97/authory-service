-- =========================================================================
-- V2__seed_initial_data.sql
-- Enterprise IAM Platform Initial Seed Data
-- Initializes Roles, Permissions, Resources, Groups, Mappings, Organizations,
-- ABAC Attributes, and Default Administrator & Standard Users.
-- =========================================================================

-- =========================================================================
-- 1. SEED RBAC ROLES
-- =========================================================================
INSERT INTO rbac.roles (id, code, name, created_at, updated_at, version)
VALUES 
    ('a0000000-0000-0000-0000-000000000001', 'SUPER_ADMIN', 'Super Administrator', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('a0000000-0000-0000-0000-000000000002', 'ADMIN', 'System Administrator', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('a0000000-0000-0000-0000-000000000003', 'USER', 'Standard User', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code) DO NOTHING;

-- =========================================================================
-- 2. SEED RBAC RESOURCES
-- =========================================================================
INSERT INTO rbac.resources (id, code, name, created_at, updated_at, version)
VALUES 
    ('b0000000-0000-0000-0000-000000000001', 'USER_MANAGEMENT', 'User Management Resource', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('b0000000-0000-0000-0000-000000000002', 'ORGANIZATION_MANAGEMENT', 'Organization Management Resource', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('b0000000-0000-0000-0000-000000000003', 'RBAC_MANAGEMENT', 'RBAC Management Resource', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('b0000000-0000-0000-0000-000000000004', 'ABAC_MANAGEMENT', 'ABAC Policy Decision Point Resource', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('b0000000-0000-0000-0000-000000000005', 'SYSTEM_ACTIVITY', 'System Activity Audit Resource', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('b0000000-0000-0000-0000-000000000006', 'DASHBOARD', 'Executive Metrics & Dashboard Resource', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code) DO NOTHING;

-- =========================================================================
-- 3. SEED RBAC PERMISSIONS
-- =========================================================================
INSERT INTO rbac.permissions (id, code, action, type, name, created_at, updated_at, version)
VALUES 
    ('c0000000-0000-0000-0000-000000000001', 'USER:READ', 'READ', 'API', 'Read Users', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('c0000000-0000-0000-0000-000000000002', 'USER:WRITE', 'WRITE', 'API', 'Create/Update Users', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('c0000000-0000-0000-0000-000000000003', 'USER:DELETE', 'DELETE', 'API', 'Delete Users', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('c0000000-0000-0000-0000-000000000004', 'ORG:READ', 'READ', 'API', 'Read Organizations', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('c0000000-0000-0000-0000-000000000005', 'ORG:WRITE', 'WRITE', 'API', 'Manage Organizations', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('c0000000-0000-0000-0000-000000000006', 'RBAC:MANAGE', 'ALL', 'API', 'Manage RBAC Policies', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code, action) DO NOTHING;

-- =========================================================================
-- 4. SEED RBAC GROUPS
-- =========================================================================
INSERT INTO rbac.groups (id, code, name, created_at, updated_at, version)
VALUES 
    ('d0000000-0000-0000-0000-000000000001', 'SUPER_ADMIN_GROUP', 'Super Administrators Group', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('d0000000-0000-0000-0000-000000000002', 'ADMIN_GROUP', 'System Administrators Group', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('d0000000-0000-0000-0000-000000000003', 'USER_GROUP', 'Standard Users Group', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code) DO NOTHING;

-- =========================================================================
-- 5. SEED ROLE - PERMISSION MAPPINGS
-- =========================================================================
-- Assign all permissions to SUPER_ADMIN and ADMIN
INSERT INTO rbac.role_permissions (id, role_id, permission_id, created_at, updated_at, version)
SELECT 
    gen_random_uuid(),
    r.id,
    p.id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
FROM rbac.roles r
CROSS JOIN rbac.permissions p
WHERE r.code IN ('SUPER_ADMIN', 'ADMIN')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- Assign read permissions to USER role
INSERT INTO rbac.role_permissions (id, role_id, permission_id, created_at, updated_at, version)
SELECT 
    gen_random_uuid(),
    r.id,
    p.id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
FROM rbac.roles r
CROSS JOIN rbac.permissions p
WHERE r.code = 'USER'
  AND p.code IN ('USER:READ', 'ORG:READ')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- =========================================================================
-- 6. SEED GROUP - PERMISSION MAPPINGS
-- =========================================================================
-- Assign all permissions to SUPER_ADMIN_GROUP and ADMIN_GROUP
INSERT INTO rbac.group_permissions (id, group_id, permission_id, created_at, updated_at, version)
SELECT 
    gen_random_uuid(),
    g.id,
    p.id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
FROM rbac.groups g
CROSS JOIN rbac.permissions p
WHERE g.code IN ('SUPER_ADMIN_GROUP', 'ADMIN_GROUP')
ON CONFLICT (group_id, permission_id) DO NOTHING;

-- Assign read permissions to USER_GROUP
INSERT INTO rbac.group_permissions (id, group_id, permission_id, created_at, updated_at, version)
SELECT 
    gen_random_uuid(),
    g.id,
    p.id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
FROM rbac.groups g
CROSS JOIN rbac.permissions p
WHERE g.code = 'USER_GROUP'
  AND p.code IN ('USER:READ', 'ORG:READ')
ON CONFLICT (group_id, permission_id) DO NOTHING;

-- =========================================================================
-- 7. SEED RESOURCE - PERMISSION MAPPINGS
-- =========================================================================
INSERT INTO rbac.resource_permissions (id, resource_id, permission_id, created_at, updated_at, version)
SELECT gen_random_uuid(), res.id, p.id, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0
FROM rbac.resources res
JOIN rbac.permissions p ON (
    (res.code = 'USER_MANAGEMENT' AND p.code IN ('USER:READ', 'USER:WRITE', 'USER:DELETE')) OR
    (res.code = 'ORGANIZATION_MANAGEMENT' AND p.code IN ('ORG:READ', 'ORG:WRITE')) OR
    (res.code = 'RBAC_MANAGEMENT' AND p.code = 'RBAC:MANAGE')
)
ON CONFLICT (resource_id, permission_id) DO NOTHING;

-- =========================================================================
-- 8. SEED ABAC ATTRIBUTES
-- =========================================================================
INSERT INTO abac.attributes (id, key, name, description, created_at, updated_at, version)
VALUES 
    (gen_random_uuid(), 'department', 'Department', 'Subject or resource organizational department identifier', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    (gen_random_uuid(), 'clearance_level', 'Clearance Level', 'Subject security clearance rating level (1 to 5)', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    (gen_random_uuid(), 'min_clearance_level', 'Minimum Clearance Level', 'Resource minimum required clearance level for access (1 to 5)', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    (gen_random_uuid(), 'owner_id', 'Owner Identifier', 'User identifier representing resource ownership', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    (gen_random_uuid(), 'policy_expression', 'Policy Expression', 'Dynamic SpEL expression for contextual authorization evaluation', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (key) DO NOTHING;

-- =========================================================================
-- 9. SEED DEFAULT ORGANIZATION STRUCTURE
-- =========================================================================
INSERT INTO organization.companies (id, code, name, created_at, updated_at, version)
VALUES ('f0000000-0000-0000-0000-000000000001', 'COMP-GLOBAL', 'Authory Enterprise Global Inc.', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code) DO NOTHING;

INSERT INTO organization.divisions (id, code, name, created_at, updated_at, version)
VALUES ('f0000000-0000-0000-0000-000000000002', 'DIV-ENG', 'Engineering & Security Division', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code) DO NOTHING;

INSERT INTO organization.positions (id, code, name, created_at, updated_at, version)
VALUES 
    ('f0000000-0000-0000-0000-000000000003', 'POS-LEAD', 'Lead Security Architect', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('f0000000-0000-0000-0000-000000000004', 'POS-ENG', 'Software Security Engineer', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code) DO NOTHING;

INSERT INTO organization.branches (id, code, name, company_id, created_at, updated_at, version)
VALUES ('f0000000-0000-0000-0000-000000000005', 'BR-HQ', 'Global Headquarters', 'f0000000-0000-0000-0000-000000000001', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code) DO NOTHING;

INSERT INTO organization.centers (id, code, name, division_id, created_at, updated_at, version)
VALUES ('f0000000-0000-0000-0000-000000000006', 'CTR-IAM', 'IAM Technology Center', 'f0000000-0000-0000-0000-000000000002', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code) DO NOTHING;

INSERT INTO organization.departments (id, code, name, branch_id, center_id, created_at, updated_at, version)
VALUES ('f0000000-0000-0000-0000-000000000007', 'DEPT-SEC', 'Security Operations & Governance', 'f0000000-0000-0000-0000-000000000005', 'f0000000-0000-0000-0000-000000000006', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (code) DO NOTHING;

-- =========================================================================
-- 10. SEED DEFAULT SYSTEM ADMINISTRATOR (admin / Password123!)
-- =========================================================================
-- 10.1 User Profile
INSERT INTO auth.users (id, username, email, first_name, last_name, created_at, updated_at, version)
VALUES (
    'e0000000-0000-0000-0000-000000000001',
    'admin',
    'admin@authory.internal',
    'System',
    'Administrator',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
)
ON CONFLICT (username) DO UPDATE
SET email = EXCLUDED.email,
    first_name = EXCLUDED.first_name,
    last_name = EXCLUDED.last_name,
    updated_at = CURRENT_TIMESTAMP;

-- 10.2 User Credentials (BCrypt Hash: Password123!)
INSERT INTO auth.user_credentials (id, user_id, password, failed_login_attempts, locked_until, created_at, updated_at, version)
VALUES (
    'e0000000-0000-0000-0000-000000000002',
    'e0000000-0000-0000-0000-000000000001',
    '$2a$10$AXIUK5kXNVaJm9WiMSJMJ.OlnS8pS1lY5rjnqzbqPKcgKD4BKS9o6',
    0,
    NULL,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
)
ON CONFLICT (id) DO UPDATE
SET password = EXCLUDED.password,
    failed_login_attempts = 0,
    locked_until = NULL,
    updated_at = CURRENT_TIMESTAMP;

-- 10.3 Assign Roles to admin (SUPER_ADMIN, ADMIN)
INSERT INTO rbac.user_roles (id, user_id, role_id, created_at, updated_at, version)
SELECT 
    gen_random_uuid(),
    u.id,
    r.id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
FROM auth.users u
CROSS JOIN rbac.roles r
WHERE u.username = 'admin'
  AND r.code IN ('SUPER_ADMIN', 'ADMIN')
ON CONFLICT (user_id, role_id) DO NOTHING;

-- 10.4 Assign Groups to admin (SUPER_ADMIN_GROUP, ADMIN_GROUP)
INSERT INTO rbac.user_groups (id, user_id, group_id, created_at, updated_at, version)
SELECT 
    gen_random_uuid(),
    u.id,
    g.id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
FROM auth.users u
CROSS JOIN rbac.groups g
WHERE u.username = 'admin'
  AND g.code IN ('SUPER_ADMIN_GROUP', 'ADMIN_GROUP')
ON CONFLICT (user_id, group_id) DO NOTHING;

-- 10.5 Assign Resources to admin
INSERT INTO rbac.user_resources (id, user_id, resource_id, created_at, updated_at, version)
SELECT 
    gen_random_uuid(),
    u.id,
    res.id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
FROM auth.users u
CROSS JOIN rbac.resources res
WHERE u.username = 'admin'
ON CONFLICT (user_id, resource_id) DO NOTHING;

-- 10.6 Assign ABAC Attributes to admin
INSERT INTO abac.user_attributes (id, user_id, key, value, created_at, updated_at, version)
VALUES 
    (gen_random_uuid(), 'e0000000-0000-0000-0000-000000000001', 'department', 'DEPT-SEC', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    (gen_random_uuid(), 'e0000000-0000-0000-0000-000000000001', 'clearance_level', '5', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (user_id, key) DO UPDATE
SET value = EXCLUDED.value,
    updated_at = CURRENT_TIMESTAMP;

-- =========================================================================
-- 11. SEED DEFAULT STANDARD USER (user / Password123!)
-- =========================================================================
-- 11.1 User Profile
INSERT INTO auth.users (id, username, email, first_name, last_name, created_at, updated_at, version)
VALUES (
    'e0000000-0000-0000-0000-000000000003',
    'user',
    'user@authory.internal',
    'Standard',
    'User',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
)
ON CONFLICT (username) DO UPDATE
SET email = EXCLUDED.email,
    first_name = EXCLUDED.first_name,
    last_name = EXCLUDED.last_name,
    updated_at = CURRENT_TIMESTAMP;

-- 11.2 User Credentials (BCrypt Hash: Password123!)
INSERT INTO auth.user_credentials (id, user_id, password, failed_login_attempts, locked_until, created_at, updated_at, version)
VALUES (
    'e0000000-0000-0000-0000-000000000004',
    'e0000000-0000-0000-0000-000000000003',
    '$2a$10$AXIUK5kXNVaJm9WiMSJMJ.OlnS8pS1lY5rjnqzbqPKcgKD4BKS9o6',
    0,
    NULL,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
)
ON CONFLICT (id) DO UPDATE
SET password = EXCLUDED.password,
    failed_login_attempts = 0,
    locked_until = NULL,
    updated_at = CURRENT_TIMESTAMP;

-- 11.3 Assign Role to user (USER)
INSERT INTO rbac.user_roles (id, user_id, role_id, created_at, updated_at, version)
SELECT 
    gen_random_uuid(),
    u.id,
    r.id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
FROM auth.users u
CROSS JOIN rbac.roles r
WHERE u.username = 'user'
  AND r.code = 'USER'
ON CONFLICT (user_id, role_id) DO NOTHING;

-- 11.4 Assign Group to user (USER_GROUP)
INSERT INTO rbac.user_groups (id, user_id, group_id, created_at, updated_at, version)
SELECT 
    gen_random_uuid(),
    u.id,
    g.id,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
FROM auth.users u
CROSS JOIN rbac.groups g
WHERE u.username = 'user'
  AND g.code = 'USER_GROUP'
ON CONFLICT (user_id, group_id) DO NOTHING;

-- 11.5 Assign ABAC Attributes to user
INSERT INTO abac.user_attributes (id, user_id, key, value, created_at, updated_at, version)
VALUES 
    (gen_random_uuid(), 'e0000000-0000-0000-0000-000000000003', 'department', 'DEPT-SEC', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    (gen_random_uuid(), 'e0000000-0000-0000-0000-000000000003', 'clearance_level', '1', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
ON CONFLICT (user_id, key) DO UPDATE
SET value = EXCLUDED.value,
    updated_at = CURRENT_TIMESTAMP;

-- =========================================================================
-- 12. SEED INITIAL SYSTEM ACTIVITY AUDIT LOG
-- =========================================================================
INSERT INTO auth.system_activities (id, text, icon_type, created_at, updated_at, version)
VALUES (
    gen_random_uuid(),
    'Enterprise Identity Platform initialized successfully with baseline security governance.',
    'SYSTEM_INIT',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
);
