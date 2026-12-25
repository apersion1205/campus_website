package edu.hebeu.campus.common.exception;

import edu.hebeu.campus.common.api.ErrorCode;

/**
 * 业务异常：携带错误码与可读提示，由全局异常处理器转换为统一响应。
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
