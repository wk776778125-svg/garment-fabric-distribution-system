package com.practice_distribute_v2.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.practice_distribute_v2.domain.Staff;
import com.practice_distribute_v2.domain.User;
import com.practice_distribute_v2.mapper.StaffMapper;
import com.practice_distribute_v2.mapper.UserMapper;
import com.practice_distribute_v2.security.AuthSessionService;
import com.practice_distribute_v2.security.PasswordService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/staff")
public class StaffController {

    private final StaffMapper staffMapper;
    private final UserMapper userMapper;
    private final PasswordService passwordService;
    private final AuthSessionService authSessionService;

    public StaffController(StaffMapper staffMapper,
                           UserMapper userMapper,
                           PasswordService passwordService,
                           AuthSessionService authSessionService) {
        this.staffMapper = staffMapper;
        this.userMapper = userMapper;
        this.passwordService = passwordService;
        this.authSessionService = authSessionService;
    }

    @GetMapping
    public Map<String, Object> list(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) String groupNum,
            @RequestParam(required = false) String workNum) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isManagerOrAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员或员工管理员可查看员工信息");
            return res;
        }
        // 员工管理页常用筛选：按分组查看、按工号搜索。
        // 这里返回时顺手把关联的登录账号信息带出来，前端不用再额外查 user 表。
        LambdaQueryWrapper<Staff> q = new LambdaQueryWrapper<>();
        if (groupNum != null && !groupNum.isBlank()) {
            q.eq(Staff::getGroupNum, groupNum.trim());
        }
        if (workNum != null && !workNum.isBlank()) {
            q.like(Staff::getWorkNum, workNum.trim());
        }
        q.orderByAsc(Staff::getWorkNum);
        IPage<Staff> p = staffMapper.selectPage(new Page<>(page, size), q);
        Map<String, User> userById = buildUserByIds(p.getRecords().stream()
                .map(Staff::getUserId)
                .collect(Collectors.toSet()));

        List<Map<String, Object>> rows = p.getRecords().stream()
                .map(staff -> toStaffRow(staff, userById.get(staff.getUserId())))
                .collect(Collectors.toList());
        Map<String, Object> data = new HashMap<>();
        data.put("records", rows);
        data.put("total", p.getTotal());
        data.put("current", p.getCurrent());
        data.put("size", p.getSize());
        res.put("code", 200);
        res.put("data", data);
        return res;
    }

    @PostMapping
    public Map<String, Object> create(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isManagerOrAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员或员工管理员可添加员工");
            return res;
        }
        String username = body.get("username") != null ? body.get("username").toString() : null;
        String workNum = body.get("workNum") != null ? body.get("workNum").toString() : null;
        String groupNum = body.get("groupNum") != null ? body.get("groupNum").toString() : null;
        String password = body.get("password") != null ? body.get("password").toString() : null;
        // 员工管理和账号管理复用了这个接口：
        // role=WORKER 时同时创建 user + staff；其他管理类账号只创建 user。
        String role = normalizeRole(body.get("role") != null ? body.get("role").toString() : null);
        Object cf = body.get("capacityFactor");

        if (username == null || username.isBlank()) {
            res.put("code", 400);
            res.put("message", "用户名不能为空");
            return res;
        }
        if ("WORKER".equals(role) && (workNum == null || workNum.isBlank())) {
            res.put("code", 400);
            res.put("message", "工号不能为空");
            return res;
        }

        if ("WORKER".equals(role)) {
            // 普通员工工号用于现场分配和任务展示，必须唯一；
            // 用户名/密码只用于登录，不作为车间沟通标识。
            LambdaQueryWrapper<Staff> sq = new LambdaQueryWrapper<>();
            sq.eq(Staff::getWorkNum, workNum.trim());
            if (staffMapper.selectCount(sq) > 0) {
                res.put("code", 400);
                res.put("message", "工号已存在");
                return res;
            }
        }

        User user;
        LambdaQueryWrapper<User> uq = new LambdaQueryWrapper<>();
        uq.eq(User::getUsername, username.trim());
        user = userMapper.selectOne(uq);
        if (user != null) {
            res.put("code", 400);
            res.put("message", "用户名已存在");
            return res;
        }
        user = new User();
        user.setId(UUID.randomUUID().toString().replace("-", ""));
        user.setUsername(username.trim());
        String rawPassword = password != null && !password.isBlank() ? password.trim() : "123456";
        // 新账号密码统一 BCrypt 入库；如果前端没传，默认 123456，便于毕业设计演示。
        user.setPassword(passwordService.encode(rawPassword));
        user.setRole(role);
        userMapper.insert(user);

        if ("WORKER".equals(role)) {
            // WORKER 需要 staff 扩展信息：工号、分组、能力系数。
            // 能力系数用于后续按能力分配任务，例如 0.8、1.2。
            Staff staff = new Staff();
            staff.setId(UUID.randomUUID().toString().replace("-", ""));
            staff.setUserId(user.getId());
            staff.setUsername(user.getUsername());
            staff.setWorkNum(workNum.trim());
            staff.setGroupNum(groupNum != null && !groupNum.toString().isBlank() ? groupNum.toString().trim() : null);
            staff.setCapacityFactor(cf != null && !cf.toString().isBlank() ? new BigDecimal(cf.toString()) : BigDecimal.ONE);
            staffMapper.insert(staff);
            res.put("data", toStaffRow(staff, user));
        } else {
            Map<String, Object> account = new HashMap<>();
            account.put("id", user.getId());
            account.put("username", user.getUsername());
            account.put("role", user.getRole());
            account.put("status", user.getStatus());
            res.put("data", account);
        }

        res.put("code", 200);
        res.put("message", "添加成功");
        return res;
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id,
            @RequestBody Map<String, Object> body) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isManagerOrAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员或员工管理员可修改员工");
            return res;
        }
        Staff staff = staffMapper.selectById(id);
        if (staff == null) {
            res.put("code", 404);
            res.put("message", "员工不存在");
            return res;
        }
        if (body.get("workNum") != null) {
            String workNum = body.get("workNum").toString();
            if (!workNum.equals(staff.getWorkNum())) {
                LambdaQueryWrapper<Staff> q = new LambdaQueryWrapper<>();
                q.eq(Staff::getWorkNum, workNum);
                if (staffMapper.selectCount(q) > 0) {
                    res.put("code", 400);
                    res.put("message", "工号已存在");
                    return res;
                }
            }
            staff.setWorkNum(workNum.trim());
        }
        if (body.get("groupNum") != null) staff.setGroupNum(body.get("groupNum").toString().trim());
        if (body.get("capacityFactor") != null && !body.get("capacityFactor").toString().isBlank()) {
            staff.setCapacityFactor(new BigDecimal(body.get("capacityFactor").toString()));
        }
        if (body.get("role") != null) {
            User user = userMapper.selectById(staff.getUserId());
            if (user != null) {
                String role = normalizeRole(body.get("role").toString());
                user.setRole(role);
                userMapper.updateById(user);
            }
        }

        if (body.get("password") != null) {
            // 密码字段允许为空：为空表示不修改密码；非空时重新 BCrypt。
            String password = body.get("password").toString();
            if (!password.isBlank()) {
                User user = userMapper.selectById(staff.getUserId());
                if (user != null) {
                    user.setPassword(passwordService.encode(password.trim()));
                    userMapper.updateById(user);
                }
            }
        }

        staffMapper.updateById(staff);
        res.put("code", 200);
        res.put("message", "修改成功");
        return res;
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isManagerOrAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员或员工管理员可删除员工");
            return res;
        }
        if (staffMapper.selectById(id) == null) {
            res.put("code", 404);
            res.put("message", "员工不存在");
            return res;
        }
        staffMapper.deleteById(id);
        res.put("code", 200);
        res.put("message", "删除成功");
        return res;
    }

    /**
     * 管理员账号列表（员工管理员/裁货员工）
     */
    @GetMapping("/admin-accounts")
    public Map<String, Object> adminAccounts(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String username) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员可查看管理账号");
            return res;
        }
        Set<String> allowRoles = new HashSet<>();
        allowRoles.add("MANAGER");
        allowRoles.add("CUTTER");
        if (role != null && !role.isBlank()) {
            String normalized = normalizeRole(role);
            if (!allowRoles.contains(normalized)) {
                res.put("code", 400);
                res.put("message", "仅支持查看 MANAGER 或 CUTTER 账号");
                return res;
            }
            allowRoles = Collections.singleton(normalized);
        }
        LambdaQueryWrapper<User> q = new LambdaQueryWrapper<>();
        q.in(User::getRole, allowRoles);
        if (username != null && !username.isBlank()) {
            q.like(User::getUsername, username.trim());
        }
        q.orderByAsc(User::getRole).orderByAsc(User::getUsername);
        List<User> users = userMapper.selectList(q);
        List<Map<String, Object>> rows = users.stream().map(this::toAccountRow).collect(Collectors.toList());
        res.put("code", 200);
        res.put("data", rows);
        return res;
    }

    /**
     * 创建员工管理员/裁货员工账号（仅管理员）
     */
    @PostMapping("/admin-accounts")
    public Map<String, Object> createAdminAccount(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody Map<String, Object> body) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员可创建管理账号");
            return res;
        }
        String username = body.get("username") != null ? body.get("username").toString().trim() : "";
        String password = body.get("password") != null ? body.get("password").toString().trim() : "";
        String role = normalizeRole(body.get("role") != null ? body.get("role").toString() : null);
        if (username.isBlank()) {
            res.put("code", 400);
            res.put("message", "用户名不能为空");
            return res;
        }
        if (!"MANAGER".equals(role) && !"CUTTER".equals(role)) {
            res.put("code", 400);
            res.put("message", "仅支持创建员工管理员或裁货员工账号");
            return res;
        }
        if (password.isBlank()) password = "123456";

        LambdaQueryWrapper<User> uq = new LambdaQueryWrapper<>();
        uq.eq(User::getUsername, username);
        if (userMapper.selectCount(uq) > 0) {
            res.put("code", 400);
            res.put("message", "用户名已存在");
            return res;
        }

        User user = new User();
        user.setId(UUID.randomUUID().toString().replace("-", ""));
        user.setUsername(username);
        user.setPassword(passwordService.encode(password));
        user.setRole(role);
        userMapper.insert(user);

        res.put("code", 200);
        res.put("message", "创建成功");
        res.put("data", toAccountRow(user));
        return res;
    }

    /**
     * 修改管理账号（仅管理员）
     */
    @PutMapping("/admin-accounts/{id}")
    public Map<String, Object> updateAdminAccount(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id,
            @RequestBody Map<String, Object> body) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员可修改管理账号");
            return res;
        }
        User user = userMapper.selectById(id);
        if (user == null) {
            res.put("code", 404);
            res.put("message", "账号不存在");
            return res;
        }
        if (!"MANAGER".equals(user.getRole()) && !"CUTTER".equals(user.getRole())) {
            res.put("code", 400);
            res.put("message", "仅支持修改员工管理员或裁货员工账号");
            return res;
        }

        if (body.get("username") != null) {
            String username = body.get("username").toString().trim();
            if (username.isBlank()) {
                res.put("code", 400);
                res.put("message", "用户名不能为空");
                return res;
            }
            LambdaQueryWrapper<User> q = new LambdaQueryWrapper<>();
            q.eq(User::getUsername, username);
            User exist = userMapper.selectOne(q);
            if (exist != null && !Objects.equals(exist.getId(), user.getId())) {
                res.put("code", 400);
                res.put("message", "用户名已存在");
                return res;
            }
            user.setUsername(username);
        }
        if (body.get("password") != null) {
            String password = body.get("password").toString().trim();
            if (!password.isBlank()) {
                user.setPassword(passwordService.encode(password));
            }
        }
        if (body.get("role") != null) {
            String role = normalizeRole(body.get("role").toString());
            if (!"MANAGER".equals(role) && !"CUTTER".equals(role)) {
                res.put("code", 400);
                res.put("message", "角色仅支持 MANAGER 或 CUTTER");
                return res;
            }
            user.setRole(role);
        }
        userMapper.updateById(user);
        res.put("code", 200);
        res.put("message", "修改成功");
        res.put("data", toAccountRow(user));
        return res;
    }

    /**
     * 删除管理账号（仅管理员）
     */
    @DeleteMapping("/admin-accounts/{id}")
    public Map<String, Object> deleteAdminAccount(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String id) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员可删除管理账号");
            return res;
        }
        User user = userMapper.selectById(id);
        if (user == null) {
            res.put("code", 404);
            res.put("message", "账号不存在");
            return res;
        }
        if (!"MANAGER".equals(user.getRole()) && !"CUTTER".equals(user.getRole())) {
            res.put("code", 400);
            res.put("message", "仅支持删除员工管理员或裁货员工账号");
            return res;
        }
        userMapper.deleteById(id);
        res.put("code", 200);
        res.put("message", "删除成功");
        return res;
    }

    private String normalizeRole(String role) {
        if ("ADMIN".equalsIgnoreCase(role)) return "ADMIN";
        if ("MANAGER".equalsIgnoreCase(role)) return "MANAGER";
        if ("CUTTER".equalsIgnoreCase(role)) return "CUTTER";
        return "WORKER";
    }

    private Map<String, User> buildUserByIds(Set<String> ids) {
        if (ids == null || ids.isEmpty()) return Collections.emptyMap();
        List<User> users = userMapper.selectBatchIds(ids);
        if (users == null || users.isEmpty()) return Collections.emptyMap();
        return users.stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
    }

    private Map<String, Object> toStaffRow(Staff staff, User user) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", staff.getId());
        row.put("userId", staff.getUserId());
        row.put("username", staff.getUsername());
        row.put("workNum", staff.getWorkNum());
        row.put("groupNum", staff.getGroupNum());
        row.put("capacityFactor", staff.getCapacityFactor());
        row.put("role", user != null && user.getRole() != null ? user.getRole() : "WORKER");
        return row;
    }

    private Map<String, Object> toAccountRow(User user) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", user.getId());
        row.put("username", user.getUsername());
        row.put("role", user.getRole());
        row.put("status", user.getStatus());
        return row;
    }
}
