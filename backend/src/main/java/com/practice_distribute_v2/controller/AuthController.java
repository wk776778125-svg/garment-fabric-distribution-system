package com.practice_distribute_v2.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.practice_distribute_v2.domain.User;
import com.practice_distribute_v2.dto.LoginRequest;
import com.practice_distribute_v2.dto.LoginResponse;
import com.practice_distribute_v2.mapper.UserMapper;
import com.practice_distribute_v2.security.AuthTokenService;
import com.practice_distribute_v2.security.PasswordService;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserMapper userMapper;
    private final PasswordService passwordService;
    private final AuthTokenService authTokenService;

    public AuthController(UserMapper userMapper, PasswordService passwordService, AuthTokenService authTokenService) {
        this.userMapper = userMapper;
        this.passwordService = passwordService;
        this.authTokenService = authTokenService;
    }

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody LoginRequest request) {
        Map<String, Object> res = new HashMap<>();
        if (request == null || request.getUsername() == null || request.getUsername().isBlank()
                || request.getPassword() == null || request.getPassword().isBlank()) {
            res.put("code", 400);
            res.put("message", "用户名和密码不能为空");
            return res;
        }
        LambdaQueryWrapper<User> lqw = new LambdaQueryWrapper<>();
        lqw.eq(User::getUsername, request.getUsername());
        User exist = userMapper.selectOne(lqw);
        if (exist != null) {
            res.put("code", 400);
            res.put("message", "用户名已存在");
            return res;
        }
        User user = new User();
        user.setId(UUID.randomUUID().toString().replace("-", ""));
        user.setUsername(request.getUsername());
        user.setPassword(passwordService.encode(request.getPassword()));
        user.setRole("WORKER");
        userMapper.insert(user);
        res.put("code", 200);
        res.put("message", "注册成功");
        return res;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest request) {
        Map<String, Object> res = new HashMap<>();
        if (request == null || request.getUsername() == null || request.getUsername().isBlank()
                || request.getPassword() == null || request.getPassword().isBlank()) {
            res.put("code", 400);
            res.put("message", "用户名和密码不能为空");
            return res;
        }
        LambdaQueryWrapper<User> lqw = new LambdaQueryWrapper<>();
        lqw.eq(User::getUsername, request.getUsername());
        User user = userMapper.selectOne(lqw);
        if (user == null || !passwordService.matches(request.getPassword(), user.getPassword())) {
            res.put("code", 401);
            res.put("message", "用户名或密码错误");
            return res;
        }
        // 登录时自动升级历史明文密码为 BCrypt。
        // 这是为了兼容早期数据库里已经存在的账号，同时逐步消除明文密码。
        if (!passwordService.isBcryptHash(user.getPassword())) {
            user.setPassword(passwordService.encode(request.getPassword()));
            userMapper.updateById(user);
        }
        LoginResponse data = new LoginResponse();
        data.setUserId(user.getId());
        data.setUsername(user.getUsername());
        data.setRole(user.getRole());
        data.setToken(authTokenService.issueToken(user));
        res.put("code", 200);
        res.put("message", "登录成功");
        res.put("data", data);
        return res;
    }
}
