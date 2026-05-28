package org.example.back.config;

import lombok.RequiredArgsConstructor;
import org.example.back.interceptor.ChatWebSocketHandler;
import org.example.back.util.JwtUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final ChatWebSocketHandler chatWebSocketHandler;
    private final JwtUtil jwtUtil;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(chatWebSocketHandler, "/ws/chat")
                .setAllowedOriginPatterns("*")
                .addInterceptors(new HandshakeInterceptor() {
                    @Override
                    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
                                                   Map<String, Object> attributes) {
                        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
                            return false;
                        }
                        String auth = servletRequest.getServletRequest().getHeader("Authorization");
                        if (auth == null || auth.isBlank()) {
                            return false;
                        }
                        String token = auth.trim();
                        while (token.startsWith("Bearer ")) {
                            token = token.substring(7).trim();
                        }
                        try {
                            Long userId = jwtUtil.getUserId(jwtUtil.parseToken(token));
                            attributes.put("userId", userId);
                            return true;
                        } catch (Exception e) {
                            return false;
                        }
                    }

                    @Override
                    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Exception exception) {
                    }
                });
    }
}
