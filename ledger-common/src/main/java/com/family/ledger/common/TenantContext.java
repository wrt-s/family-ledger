package com.family.ledger.common;

/**
 * 请求上下文：存放当前登录用户与家庭 ID。
 * 由 JWT 过滤器在请求入口写入，在出口清理，全程 ThreadLocal 隔离。
 * MyBatis-Plus 租户插件从这里读取 familyId 自动拼接查询条件。
 */
public final class TenantContext {

    private static final ThreadLocal<Long> FAMILY_ID = new ThreadLocal<>();
    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<String> ROLE = new ThreadLocal<>();

    private TenantContext() {}

    public static void set(Long familyId, Long userId, String role) {
        FAMILY_ID.set(familyId);
        USER_ID.set(userId);
        ROLE.set(role);
    }

    public static Long getFamilyId() {
        return FAMILY_ID.get();
    }

    public static Long getUserId() {
        return USER_ID.get();
    }

    public static String getRole() {
        return ROLE.get();
    }

    public static boolean isOwner() {
        return "OWNER".equals(ROLE.get());
    }

    public static void clear() {
        FAMILY_ID.remove();
        USER_ID.remove();
        ROLE.remove();
    }
}
