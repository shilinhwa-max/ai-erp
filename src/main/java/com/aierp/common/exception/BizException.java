package com.aierp.common.exception;

/**
 * 业务异常：HTTP 200 返回，业务码由 code 表达
 * 常用码：400 参数错误 401 未认证 403 无权限 404 不存在 409 冲突 1001+ 业务规则
 */
public class BizException extends RuntimeException {

    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BizException(String message) {
        this(400, message);
    }

    public int getCode() {
        return code;
    }
}
