package com.practice_distribute_v2.security;

import com.practice_distribute_v2.domain.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
public class AuthTokenService {

    @Value("${app.auth.token-secret:practice-distribute-v2-token-secret}")
    private String tokenSecret;

    @Value("${app.auth.token-ttl-seconds:604800}")
    private long tokenTtlSeconds;

    public String issueToken(User user) {
        // 本项目没有引入完整 JWT 依赖，而是用“payload.signature”的轻量 token。
        // payload 保存 userId、role、过期时间和随机 nonce；signature 使用 HmacSHA256 防篡改。
        long exp = Instant.now().getEpochSecond() + Math.max(60L, tokenTtlSeconds);
        String nonce = UUID.randomUUID().toString().replace("-", "");
        String role = user.getRole() == null ? "WORKER" : user.getRole().trim().toUpperCase();
        String payload = user.getId() + "|" + role + "|" + exp + "|" + nonce;
        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signature = sign(payloadB64);
        return payloadB64 + "." + signature;
    }

    public TokenClaims verifyFromAuthorization(String authorizationHeader) {
        // 前端统一用 Authorization: Bearer <token> 传登录态。
        // 如果没有 Bearer 前缀，直接视为未登录，避免误把普通字符串当 token。
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return null;
        }
        String prefix = "Bearer ";
        if (!authorizationHeader.regionMatches(true, 0, prefix, 0, prefix.length())) {
            return null;
        }
        String token = authorizationHeader.substring(prefix.length()).trim();
        if (token.isBlank()) {
            return null;
        }
        return verify(token);
    }

    public TokenClaims verify(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 2) {
            return null;
        }
        String payloadB64 = parts[0];
        String signature = parts[1];
        // 先验签再解析 payload，避免用户伪造 role 或过期时间。
        String expected = sign(payloadB64);
        if (!constantTimeEquals(signature, expected)) {
            return null;
        }
        byte[] payloadBytes;
        try {
            payloadBytes = Base64.getUrlDecoder().decode(payloadB64);
        } catch (IllegalArgumentException e) {
            return null;
        }
        String payload = new String(payloadBytes, StandardCharsets.UTF_8);
        String[] fields = payload.split("\\|");
        if (fields.length < 4) {
            return null;
        }
        long exp;
        try {
            exp = Long.parseLong(fields[2]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (Instant.now().getEpochSecond() > exp) {
            return null;
        }
        TokenClaims claims = new TokenClaims();
        claims.setUserId(fields[0]);
        claims.setRole(fields[1]);
        claims.setExpiresAt(exp);
        return claims;
    }

    private String sign(String payloadB64) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec key = new SecretKeySpec(tokenSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(key);
            byte[] signature = mac.doFinal(payloadB64.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (Exception e) {
            throw new IllegalStateException("签名失败", e);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        // 使用 MessageDigest.isEqual 降低签名比较时的时序侧信道风险。
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    public static class TokenClaims {
        private String userId;
        private String role;
        private long expiresAt;

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getRole() {
            return role;
        }

        public void setRole(String role) {
            this.role = role;
        }

        public long getExpiresAt() {
            return expiresAt;
        }

        public void setExpiresAt(long expiresAt) {
            this.expiresAt = expiresAt;
        }
    }
}
