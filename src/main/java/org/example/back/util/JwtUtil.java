//package org.example.back.util;
//
//import io.jsonwebtoken.Claims;
//import io.jsonwebtoken.JwtException;
//import io.jsonwebtoken.Jwts;
//import io.jsonwebtoken.security.Keys;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.stereotype.Component;
//
//import javax.crypto.SecretKey;
//import java.nio.charset.StandardCharsets;
//import java.util.Date;
//
//@Component
//public class JwtUtil {
//
//    private final SecretKey secretKey;
//    private final long expirationMs;
//
//    public JwtUtil(@Value("${jwt.secret}") String secret,
//                   @Value("${jwt.expiration-ms}") long expirationMs) {
//        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
//        this.expirationMs = expirationMs;
//    }
//
//    public String generateToken(Long userId, String openid, int role) {
//        Date now = new Date();
//        return Jwts.builder()
//                .subject(String.valueOf(userId))
//                .claim("openid", openid)
//                .claim("role", role)
//                .issuedAt(now)
//                .expiration(new Date(now.getTime() + expirationMs))
//                .signWith(secretKey)
//                .compact();
//    }
//
//    public Claims parseToken(String token) {
//        try {
//            return Jwts.parser()
//                    .verifyWith(secretKey)
//                    .build()
//                    .parseSignedClaims(token)
//                    .getPayload();
//        } catch (JwtException e) {
//            throw new JwtException("token 无效或已过期", e);
//        }
//    }
//
//    public Long getUserId(Claims claims) {
//        return Long.parseLong(claims.getSubject());
//    }
//
//    public int getRole(Claims claims) {
//        return claims.get("role", Integer.class);
//    }
//}


package org.example.back.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureException;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    private final SecretKey secretKey;
    private final long expirationMs;

    public JwtUtil(@Value("${jwt.secret}") String secret,
                   @Value("${jwt.expiration-ms}") long expirationMs) {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("JWT secret must be at least 32 bytes long!");
        }

        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    /**
     * 生成 JWT Token
     */
    public String generateToken(Long userId, String openid, int role) {
        Date now = new Date();
        Date expiration = new Date(now.getTime() + expirationMs);

        String token = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("openid", openid)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiration)
                .signWith(secretKey)
                .compact();

        return token;
    }

    /**
     * 解析 JWT Token
     */
    public Claims parseToken(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            throw new JwtException("token 已过期", e);
        } catch (SignatureException e) {
            throw new JwtException("token 签名无效", e);
        } catch (JwtException e) {
            throw new JwtException("token 无效", e);
        }
    }

    /**
     * 从 Claims 中获取用户ID
     */
    public Long getUserId(Claims claims) {
        return Long.parseLong(claims.getSubject());
    }

    /**
     * 从 Claims 中获取角色
     */
    public int getRole(Claims claims) {
        Integer role = claims.get("role", Integer.class);
        return role != null ? role : 0;
    }

    /**
     * 从 Claims 中获取 OpenID
     */
    public String getOpenid(Claims claims) {
        return claims.get("openid", String.class);
    }
}
