package edu.hebeu.campus.security;

import edu.hebeu.campus.module.auth.service.TokenStore;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.List;

/**
 * 解析 Authorization: Bearer &lt;token&gt;，校验签名、类型与黑名单后写入 SecurityContext；
 * 无效令牌不在此处拒绝，由 Spring Security 对受保护接口统一返回 401。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final TokenStore tokenStore;

    public JwtAuthenticationFilter(JwtService jwtService, TokenStore tokenStore) {
        this.jwtService = jwtService;
        this.tokenStore = tokenStore;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            try {
                Claims claims = jwtService.parse(token);
                boolean isAccessToken = JwtService.TYPE_ACCESS.equals(claims.get(JwtService.CLAIM_TYPE, String.class));
                if (isAccessToken && !tokenStore.isBlacklisted(claims.getId())) {
                    Long userId = Long.valueOf(claims.getSubject());
                    if (tokenStore.isUserDisabled(userId)) {
                        // 账号被管理员禁用后，已签发令牌立即失效
                        throw new IllegalArgumentException("账号已被禁用");
                    }
                    List<String> roles = toStringList(claims.get(JwtService.CLAIM_ROLES));
                    List<String> permissions = toStringList(claims.get(JwtService.CLAIM_PERMISSIONS));
                    LoginUser principal = new LoginUser(userId, roles, permissions);
                    List<SimpleGrantedAuthority> authorities = permissions.stream()
                            .map(SimpleGrantedAuthority::new)
                            .toList();
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (JwtException | IllegalArgumentException ex) {
                SecurityContextHolder.clearContext();
                request.setAttribute("jwt.error", ex.getMessage());
            }
        }
        filterChain.doFilter(request, response);
    }

    private List<String> toStringList(Object value) {
        if (value instanceof Collection<?> collection) {
            return collection.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
