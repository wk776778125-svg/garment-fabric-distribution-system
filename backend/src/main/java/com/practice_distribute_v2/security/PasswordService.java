package com.practice_distribute_v2.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class PasswordService {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public String encode(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null || encodedPassword.isBlank()) {
            return false;
        }
        if (isBcryptHash(encodedPassword)) {
            return encoder.matches(rawPassword, encodedPassword);
        }
        // 兼容历史明文密码，避免老账号直接失效。
        // 登录成功后 AuthController 会自动把明文密码升级成 BCrypt。
        return rawPassword.equals(encodedPassword);
    }

    public boolean isBcryptHash(String passwordInDb) {
        return passwordInDb != null && passwordInDb.matches("^\\$2[aby]\\$\\d{2}\\$.*");
    }
}
