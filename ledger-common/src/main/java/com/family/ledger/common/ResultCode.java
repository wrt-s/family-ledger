package com.family.ledger.common;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 全局错误码。号段规划：1xxx 通用，2xxx 认证，3xxx 家庭，4xxx 记账，5xxx 预算。
 * 后期拆微服务时各服务按号段认领，避免冲突。
 */
@Getter
@AllArgsConstructor
public enum ResultCode {

    SUCCESS(0, "success"),

    PARAM_ERROR(1001, "参数错误"),
    TOO_MANY_REQUESTS(1002, "操作过于频繁，请稍后再试"),
    NOT_FOUND(1004, "资源不存在"),
    SERVER_ERROR(1500, "服务内部错误"),

    UNAUTHORIZED(2001, "未登录或登录已过期"),
    FORBIDDEN(2003, "无权限执行此操作"),
    LOGIN_FAILED(2004, "用户名或密码错误"),
    USER_EXISTS(2005, "用户名已存在"),

    FAMILY_NOT_JOINED(3001, "尚未加入任何家庭"),
    INVITE_INVALID(3002, "邀请码无效或已过期"),
    FAMILY_FULL(3003, "家庭成员数已达上限"),
    MEMBER_NOT_FOUND(3004, "家庭成员不存在"),
    CANNOT_REMOVE_SELF(3005, "请使用退出家庭功能，不能直接移除自己"),
    OWNER_CANNOT_LEAVE(3006, "户主不能直接退出，请先转让户主"),
    ROLE_NOT_ALLOWED(3007, "仅能将成员设为管理员或普通成员"),

    ACCOUNT_NOT_FOUND(4001, "账户不存在"),
    CATEGORY_NOT_FOUND(4002, "分类不存在"),
    TRANSACTION_NOT_FOUND(4003, "账单不存在"),
    INSUFFICIENT_BALANCE(4004, "账户余额不足"),
    RESOURCE_IN_USE(4005, "该记录已被账单或预算引用，不能删除，请先归档"),
    BUILT_IN_FORBIDDEN(4006, "系统预置分类不能删除，可归档隐藏"),

    BUDGET_EXCEEDED(5001, "预算已超支"),

    AI_NOT_CONFIGURED(6001, "未配置大模型密钥，请在环境变量设置 DEEPSEEK_API_KEY"),
    AI_PARSE_FAILED(6002, "智能解析失败，请稍后重试或手动记账");

    private final int code;
    private final String message;
}
