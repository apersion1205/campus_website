package edu.hebeu.campus.module.auth.sso;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;

/**
 * 模拟模式下的占位实现：真实跳转/回调流程只在 cas 模式下启用，开发环境使用 /auth/sso/mock-login。
 */
public class MockSsoClient implements SsoClient {

    @Override
    public SsoUser validateTicket(String ticket, String serviceUrl) {
        throw new BusinessException(ErrorCode.SSO_ERROR, "当前为模拟登录模式，未启用真实统一身份认证");
    }
}
