package edu.hebeu.campus.module.auth.sso;

/**
 * 统一身份认证适配接口：隔离具体协议（当前提供 Mock 与标准 CAS 2.0/3.0 协议实现）。
 */
public interface SsoClient {

    /**
     * 使用 CAS service ticket 向认证服务器校验并换取用户身份。
     *
     * @param ticket     回调携带的一次性票据（如 ST-xxxx）
     * @param serviceUrl 发起登录时使用的完整 service 地址（必须与授权请求一致）
     * @return 用户身份信息
     */
    SsoUser validateTicket(String ticket, String serviceUrl);
}
