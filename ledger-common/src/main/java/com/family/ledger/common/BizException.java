package com.family.ledger.common;

import lombok.Getter;

/**
 * 业务异常。抛出后由全局异常处理器转成统一响应，避免 Controller 里到处 try-catch。
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;

    public BizException(ResultCode rc) {
        super(rc.getMessage());
        this.code = rc.getCode();
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }
}
