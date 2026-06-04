package com.practice_distribute_v2.security;

import com.practice_distribute_v2.domain.User;
import com.practice_distribute_v2.mapper.UserMapper;
import org.springframework.stereotype.Service;

@Service
public class AuthSessionService {

    private final AuthTokenService authTokenService;
    private final UserMapper userMapper;

    public AuthSessionService(AuthTokenService authTokenService, UserMapper userMapper) {
        this.authTokenService = authTokenService;
        this.userMapper = userMapper;
    }

    public User authenticate(String authorizationHeader) {
        // 所有需要登录态的接口都走这里：
        // 1. 验证 token 签名和过期时间；
        // 2. 根据 token 中的 userId 回查数据库；
        // 3. 再校验 token 角色与数据库角色一致。
        AuthTokenService.TokenClaims claims = authTokenService.verifyFromAuthorization(authorizationHeader);
        if (claims == null || claims.getUserId() == null || claims.getUserId().isBlank()) {
            return null;
        }
        User user = userMapper.selectById(claims.getUserId());
        if (user == null) {
            return null;
        }
        if (claims.getRole() != null && user.getRole() != null
                && !claims.getRole().equalsIgnoreCase(user.getRole())) {
            // token 角色和数据库角色不一致，拒绝使用（例如权限被收回后旧 token）。
            return null;
        }
        return user;
    }

    public boolean isAdmin(User user) {
        return user != null && "ADMIN".equalsIgnoreCase(user.getRole());
    }

    public boolean isManager(User user) {
        return user != null && "MANAGER".equalsIgnoreCase(user.getRole());
    }

    public boolean isManagerOrAdmin(User user) {
        return isAdmin(user) || isManager(user);
    }

    public boolean isSelf(User user, String userId) {
        return user != null && userId != null && userId.equals(user.getId());
    }
}
