package edu.hebeu.campus.common.api;

/**
 * 业务错误码，编码规则见《需求规格说明书》7.3 节。
 */
public enum ErrorCode {

    SUCCESS(0, "ok"),

    BAD_REQUEST(40000, "请求参数错误"),
    VALIDATION_FAILED(40001, "参数校验失败"),
    ILLEGAL_STATE(40002, "当前状态不允许该操作"),

    UNAUTHORIZED(40101, "未登录或登录已过期"),
    TOKEN_EXPIRED(40102, "令牌已过期"),
    TOKEN_INVALID(40103, "令牌无效或已失效"),

    FORBIDDEN(40301, "权限不足"),
    ACCOUNT_DISABLED(40302, "账号已被禁用"),

    NOT_FOUND(40401, "资源不存在"),

    CONFLICT(40901, "业务冲突"),
    TOO_MANY_REQUESTS(42901, "请求过于频繁，请稍后再试"),

    INTERNAL_ERROR(50001, "系统内部错误"),
    SSO_ERROR(50002, "统一身份认证失败"),
    JW_UNAVAILABLE(50003, "教务系统暂不可用"),
    EXTERNAL_UNAVAILABLE(50004, "外部服务暂不可用");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
