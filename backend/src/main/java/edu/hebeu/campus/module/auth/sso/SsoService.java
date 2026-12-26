package edu.hebeu.campus.module.auth.sso;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.SsoProperties;
import edu.hebeu.campus.module.auth.service.LoginCodeStore;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.service.UserAccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 统一身份认证登录编排（与协议无关）：
 * 发起登录（生成 state 存 Redis → 302 认证服务器）→ 回调（校验 state → 校验票据换取身份 → 首次登录自动建号 → 生成一次性登录码 → 302 前端 /auth/callback）。
 */
@Service
public class SsoService {

    private static final Logger log = LoggerFactory.getLogger(SsoService.class);

    private final SsoClient ssoClient;
    private final SsoStateStore stateStore;
    private final UserAccountService accountService;
    private final LoginCodeStore loginCodeStore;
    private final SsoProperties properties;

    public SsoService(SsoClient ssoClient,
                      SsoStateStore stateStore,
                      UserAccountService accountService,
                      LoginCodeStore loginCodeStore,
                      SsoProperties properties) {
        this.ssoClient = ssoClient;
        this.stateStore = stateStore;
        this.accountService = accountService;
        this.loginCodeStore = loginCodeStore;
        this.properties = properties;
    }

    /**
     * 构造认证服务器授权地址。
     *
     * @param redirect         登录成功后前端站内跳转路径（仅允许站内相对路径）
     * @param callbackBaseUrl  后端回调地址（如 https://domain/api/v1/auth/sso/callback）
     */
    public String startLogin(String redirect, String callbackBaseUrl) {
        if (!properties.isCasMode()) {
            throw new BusinessException(ErrorCode.SSO_ERROR, "当前为模拟登录模式，请使用模拟登录入口");
        }
        String safeRedirect = sanitizeRedirect(redirect);
        String state = stateStore.create(safeRedirect);
        String serviceUrl = callbackBaseUrl + "?state=" + state;
        return properties.casBaseUrlOrDefault() + properties.casLoginPathOrDefault()
                + "?service=" + urlEncode(serviceUrl);
    }

    /**
     * 处理认证服务器回调，返回需要 302 跳转的前端地址（成功跳转 /auth/callback?code=...，失败跳转登录页并携带 ssoError）。
     */
    public String handleCallback(String state, String ticket, String callbackBaseUrl) {
        if (!properties.isCasMode()) {
            return errorRedirect("当前未启用真实统一身份认证");
        }
        try {
            if (state == null || state.isBlank()) {
                return errorRedirect("登录 state 参数缺失，请重新登录");
            }
            String redirect = stateStore.consume(state);
            if (redirect == null) {
                return errorRedirect("登录 state 参数无效或已过期，请重新登录");
            }
            if (ticket == null || ticket.isBlank()) {
                return errorRedirect("缺少统一身份认证票据，请重新登录");
            }
            String serviceUrl = callbackBaseUrl + "?state=" + state;
            SsoUser ssoUser = ssoClient.validateTicket(ticket, serviceUrl);
            if (ssoUser == null || ssoUser.studentNo() == null || ssoUser.studentNo().isBlank()) {
                return errorRedirect("统一身份认证未返回有效学号");
            }
            SysUser user = accountService.findOrCreateFromSso(ssoUser.studentNo().trim(), ssoUser.realName(),
                    ssoUser.college(), ssoUser.major());
            String code = loginCodeStore.create(user.getId());
            String base = properties.frontendCallbackUrlOrDefault();
            return base + (base.contains("?") ? "&" : "?") + "code=" + urlEncode(code)
                    + "&redirect=" + urlEncode(sanitizeRedirect(redirect));
        } catch (BusinessException ex) {
            log.warn("统一身份认证回调失败: {}", ex.getMessage());
            return errorRedirect(ex.getMessage());
        } catch (Exception ex) {
            log.error("统一身份认证回调异常", ex);
            return errorRedirect("统一身份认证登录失败，请稍后重试");
        }
    }

    /** 仅允许站内相对路径，防止开放重定向 */
    public static String sanitizeRedirect(String redirect) {
        if (redirect == null) {
            return "/";
        }
        String value = redirect.trim();
        if (value.isEmpty() || !value.startsWith("/") || value.startsWith("//") || value.startsWith("/\\")
                || value.contains("\\") || value.contains("\r") || value.contains("\n")) {
            return "/";
        }
        return value;
    }

    private String errorRedirect(String message) {
        String base = properties.frontendLoginUrlOrDefault();
        return base + (base.contains("?") ? "&" : "?") + "ssoError=" + urlEncode(message);
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
