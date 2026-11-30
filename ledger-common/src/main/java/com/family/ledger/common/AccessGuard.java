package com.family.ledger.common;

/**
 * 租户与角色校验。业务服务入口统一调用，避免漏检。
 */
public final class AccessGuard {

    private AccessGuard() {}

    public static Long requireFamily() {
        Long familyId = TenantContext.getFamilyId();
        if (familyId == null) {
            throw new BizException(ResultCode.FAMILY_NOT_JOINED);
        }
        return familyId;
    }

    /** 户主或管理员 */
    public static void requireManager() {
        requireFamily();
        String role = TenantContext.getRole();
        if (!"OWNER".equals(role) && !"ADMIN".equals(role)) {
            throw new BizException(ResultCode.FORBIDDEN);
        }
    }

    public static void requireOwner() {
        requireFamily();
        if (!TenantContext.isOwner()) {
            throw new BizException(ResultCode.FORBIDDEN);
        }
    }

    public static boolean isManager() {
        String role = TenantContext.getRole();
        return "OWNER".equals(role) || "ADMIN".equals(role);
    }

    public static boolean isOwner() {
        return TenantContext.isOwner();
    }
}
