package edu.hebeu.campus.config;

import edu.hebeu.campus.module.auth.service.TokenStore;
import edu.hebeu.campus.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.List;

/**
 * WebSocket STOMP 配置：端点 /ws（原生 WebSocket，不启用 SockJS），
 * 客户端在 STOMP CONNECT 帧的 Authorization 头携带 Access Token 完成鉴权。
 * 简单代理广播：/topic/announcement（公告），点对点：/user/queue/notify（私信与未读数）。
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final TokenStore tokenStore;
    private final List<String> allowedOrigins;

    public WebSocketConfig(JwtService jwtService,
                           TokenStore tokenStore,
                           @Value("${campus.cors.allowed-origins:http://localhost:5173}") List<String> allowedOrigins) {
        this.jwtService = jwtService;
        this.tokenStore = tokenStore;
        this.allowedOrigins = allowedOrigins.stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins.toArray(String[]::new));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
                    String token = accessor.getFirstNativeHeader("Authorization");
                    if (token == null) {
                        token = accessor.getFirstNativeHeader("authorization");
                    }
                    Long userId = verifyAccessToken(token);
                    if (userId == null) {
                        throw new MessagingException("WebSocket 鉴权失败：缺少或无效的访问令牌");
                    }
                    accessor.setUser(new StompPrincipal(String.valueOf(userId)));
                }
                return message;
            }
        });
    }

    private Long verifyAccessToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return null;
        }
        String token = rawToken.startsWith(BEARER_PREFIX) ? rawToken.substring(BEARER_PREFIX.length()).trim() : rawToken.trim();
        try {
            Claims claims = jwtService.parse(token);
            boolean isAccessToken = JwtService.TYPE_ACCESS.equals(claims.get(JwtService.CLAIM_TYPE, String.class));
            if (!isAccessToken || tokenStore.isBlacklisted(claims.getId())) {
                return null;
            }
            return Long.valueOf(claims.getSubject());
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }
}
