package edu.hebeu.campus.config;

import edu.hebeu.campus.module.system.service.OperationLogService;
import edu.hebeu.campus.security.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * 管理后台写操作审计：对 /api/v1/admin/** 下的 POST/PUT/DELETE/PATCH 请求记录操作人、动作、对象与 IP。
 */
@Component
public class OperationLogInterceptor implements HandlerInterceptor {

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "DELETE", "PATCH");
    private static final String ADMIN_PREFIX = "/api/v1/admin/";
    private static final String OPERATOR_ID_ATTR = "audit.operatorId";
    private static final String OPERATOR_NAME_ATTR = "audit.operatorName";

    private final OperationLogService operationLogService;

    public OperationLogInterceptor(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser loginUser) {
            request.setAttribute(OPERATOR_ID_ATTR, loginUser.id());
            request.setAttribute(OPERATOR_NAME_ATTR, loginUser.roles() == null ? null : String.join("/", loginUser.roles()));
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if (!WRITE_METHODS.contains(request.getMethod())) {
            return;
        }
        String uri = request.getRequestURI();
        if (uri == null || !uri.startsWith(ADMIN_PREFIX)) {
            return;
        }
        Object operatorId = request.getAttribute(OPERATOR_ID_ATTR);
        if (!(operatorId instanceof Long userId)) {
            return;
        }
        String operatorName = (String) request.getAttribute(OPERATOR_NAME_ATTR);
        String rest = uri.substring(ADMIN_PREFIX.length());
        String[] parts = rest.split("/");
        String targetType = parts.length > 0 && !parts[0].isBlank() ? parts[0] : null;
        String targetId = parts.length > 1 && parts[1].matches("\\d+") ? parts[1] : null;
        StringBuilder detail = new StringBuilder(request.getMethod()).append(' ').append(uri);
        if (request.getQueryString() != null && !request.getQueryString().isBlank()) {
            detail.append('?').append(request.getQueryString());
        }
        if (ex != null) {
            detail.append(" [error: ").append(ex.getClass().getSimpleName()).append(']');
        }
        operationLogService.record(userId, operatorName, request.getMethod() + " " + uri, targetType, targetId,
                detail.toString(), clientIp(request));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }
}
