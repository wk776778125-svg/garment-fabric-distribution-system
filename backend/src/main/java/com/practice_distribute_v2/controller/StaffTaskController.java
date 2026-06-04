package com.practice_distribute_v2.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.practice_distribute_v2.domain.Staff;
import com.practice_distribute_v2.domain.StaffTask;
import com.practice_distribute_v2.domain.StaffTaskItem;
import com.practice_distribute_v2.domain.CutSheetCore;
import com.practice_distribute_v2.domain.CutSheetBundle;
import com.practice_distribute_v2.domain.User;
import com.practice_distribute_v2.mapper.CutSheetCoreMapper;
import com.practice_distribute_v2.mapper.CutSheetBundleMapper;
import com.practice_distribute_v2.mapper.StaffMapper;
import com.practice_distribute_v2.mapper.StaffTaskItemMapper;
import com.practice_distribute_v2.mapper.StaffTaskMapper;
import com.practice_distribute_v2.security.AuthSessionService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 普通员工：我的任务、改完成状态、本月/上月完成件数明细
 */
@RestController
@RequestMapping("/api/staff")
public class StaffTaskController {

    private final StaffMapper staffMapper;
    private final StaffTaskMapper staffTaskMapper;
    private final StaffTaskItemMapper staffTaskItemMapper;
    private final CutSheetCoreMapper cutSheetCoreMapper;
    private final CutSheetBundleMapper cutSheetBundleMapper;
    private final AuthSessionService authSessionService;

    public StaffTaskController(StaffMapper staffMapper,
                               StaffTaskMapper staffTaskMapper,
                               StaffTaskItemMapper staffTaskItemMapper,
                               CutSheetCoreMapper cutSheetCoreMapper,
                               CutSheetBundleMapper cutSheetBundleMapper,
                               AuthSessionService authSessionService) {
        this.staffMapper = staffMapper;
        this.staffTaskMapper = staffTaskMapper;
        this.staffTaskItemMapper = staffTaskItemMapper;
        this.cutSheetCoreMapper = cutSheetCoreMapper;
        this.cutSheetBundleMapper = cutSheetBundleMapper;
        this.authSessionService = authSessionService;
    }

    /**
     * 我的任务：根据 userId 查 staff，再查该员工所有任务（含扎货明细与共同分配工号）。
     * 权限口径：普通员工只能看自己的任务；管理员可代查，方便调试和管理。
     */
    @GetMapping("/my-tasks")
    public Map<String, Object> myTasks(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam String userId) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (loginUser == null) {
            res.put("code", 401);
            res.put("message", "请先登录");
            return res;
        }
        if (!authSessionService.isAdmin(loginUser) && !authSessionService.isSelf(loginUser, userId)) {
            res.put("code", 403);
            res.put("message", "仅可查看自己的任务");
            return res;
        }
        Staff staff = staffMapper.selectOne(new LambdaQueryWrapper<Staff>().eq(Staff::getUserId, userId));
        if (staff == null) {
            res.put("code", 200);
            res.put("data", Collections.emptyList());
            res.put("totalPieces", 0);
            return res;
        }
        // staff_task 是“一名员工在一张裁单/客户裁单上的汇总任务”，
        // staff_task_item 才是具体扎号、尺码、件数明细。
        List<StaffTask> tasks = staffTaskMapper.selectList(
                new LambdaQueryWrapper<StaffTask>().eq(StaffTask::getStaffId, staff.getId()).orderByDesc(StaffTask::getId));
        Set<String> cutSheetIds = tasks.stream()
                .map(StaffTask::getCutSheetId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, CutSheetCore> coreById = cutSheetIds.isEmpty()
                ? Collections.emptyMap()
                : cutSheetCoreMapper.selectBatchIds(cutSheetIds).stream()
                .collect(Collectors.toMap(CutSheetCore::getId, c -> c, (a, b) -> a));
        List<Map<String, Object>> list = new ArrayList<>();
        int totalPieces = 0;
        for (StaffTask t : tasks) {
            totalPieces += (t.getAccount() != null ? t.getAccount() : 0);
            List<StaffTaskItem> items = staffTaskItemMapper.selectList(
                    new LambdaQueryWrapper<StaffTaskItem>().eq(StaffTaskItem::getStaffTaskId, t.getId()));
            List<Map<String, Object>> itemList = new ArrayList<>();
            for (StaffTaskItem it : items) {
                List<String> coStaffWorkNums = getCoStaffWorkNumsForBundle(it.getBundleId(), staff.getId());
                Map<String, Object> im = new HashMap<>();
                im.put("bundleNo", it.getBundleNo());
                im.put("size", it.getSize());
                im.put("pieces", it.getPieces());
                im.put("coStaffNames", coStaffWorkNums);
                itemList.add(im);
            }
            Map<String, Object> row = new HashMap<>();
            row.put("id", t.getId());
            row.put("cutSheetId", t.getCutSheetId());
            row.put("variantNumber", t.getVariantNumber());
            row.put("bedNumber", t.getBedNumber());
            row.put("clothNumber", t.getClothNumber());
            row.put("account", t.getAccount());
            row.put("status", t.getStatus());
            row.put("completedAt", t.getCompletedAt());
            CutSheetCore core = coreById.get(t.getCutSheetId());
            row.put("cutTime", core != null ? core.getCutTime() : null);
            row.put("items", itemList);
            list.add(row);
        }
        res.put("code", 200);
        res.put("data", list);
        res.put("totalPieces", totalPieces);
        return res;
    }

    /** 某扎货的共同分配工号（除当前 staff 外） */
    private List<String> getCoStaffWorkNumsForBundle(Long bundleId, String currentStaffId) {
        if (bundleId == null) return Collections.emptyList();
        List<StaffTaskItem> all = staffTaskItemMapper.selectList(
                new LambdaQueryWrapper<StaffTaskItem>().eq(StaffTaskItem::getBundleId, bundleId));
        Set<String> otherStaffIds = new HashSet<>();
        for (StaffTaskItem it : all) {
            StaffTask task = staffTaskMapper.selectById(it.getStaffTaskId());
            if (task != null && !task.getStaffId().equals(currentStaffId)) {
                otherStaffIds.add(task.getStaffId());
            }
        }
        if (otherStaffIds.isEmpty()) return Collections.emptyList();
        List<Staff> staffs = staffMapper.selectBatchIds(otherStaffIds);
        return staffs.stream()
                .map(Staff::getWorkNum)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .collect(Collectors.toList());
    }

    /** 修改任务完成状态；status=2 时写入 completed_at */
    @PatchMapping("/tasks/{taskId}")
    public Map<String, Object> updateTaskStatusPatch(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String taskId,
            @RequestBody Map<String, Object> body) {
        return updateTaskStatusInternal(authorization, taskId, body);
    }

    /** 兼容部分客户端不稳定的 PATCH：支持 PUT 更新任务状态 */
    @PutMapping("/tasks/{taskId}")
    public Map<String, Object> updateTaskStatusPut(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String taskId,
            @RequestBody Map<String, Object> body) {
        return updateTaskStatusInternal(authorization, taskId, body);
    }

    /** 兼容表单风格调用：支持 POST 更新任务状态 */
    @PostMapping("/tasks/{taskId}/status")
    public Map<String, Object> updateTaskStatusPost(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String taskId,
            @RequestBody Map<String, Object> body) {
        return updateTaskStatusInternal(authorization, taskId, body);
    }

    private Map<String, Object> updateTaskStatusInternal(String authorization, String taskId, Map<String, Object> body) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (loginUser == null) {
            res.put("code", 401);
            res.put("message", "请先登录");
            return res;
        }
        StaffTask task = staffTaskMapper.selectById(taskId);
        if (task == null) {
            res.put("code", 404);
            res.put("message", "任务不存在");
            return res;
        }
        if (!canAccessTask(loginUser, task)) {
            res.put("code", 403);
            res.put("message", "仅可修改自己的任务状态");
            return res;
        }
        Object s = body.get("status");
        if (s == null) {
            res.put("code", 400);
            res.put("message", "缺少 status");
            return res;
        }
        int status = Integer.parseInt(s.toString());
        if (status < 0 || status > 2) {
            res.put("code", 400);
            res.put("message", "status 为 0未完成 1进行中 2已完成");
            return res;
        }
        // 状态含义：0未完成、1进行中、2已完成。
        // 完成时间只在 status=2 时写入，否则清空，避免统计页误把进行中的任务算作完成。
        task.setStatus(status);
        if (status == 2) {
            task.setCompletedAt(LocalDateTime.now());
        } else {
            task.setCompletedAt(null);
        }
        staffTaskMapper.updateById(task);
        // 员工任务状态变化后，同步回写裁单状态：
        // 只要还有员工任务未完成，裁单仍是“已分配完”；全部完成后才变为“已完成”。
        refreshCutSheetState(task.getCutSheetId());
        res.put("code", 200);
        res.put("message", "已更新");
        return res;
    }

    /**
     * 裁单状态自动回写：
     * 0 未分配、2 已分配完、3 已完成
     */
    private void refreshCutSheetState(String cutSheetId) {
        if (cutSheetId == null || cutSheetId.isBlank()) return;
        CutSheetCore core = cutSheetCoreMapper.selectById(cutSheetId);
        if (core == null) return;

        List<StaffTask> tasks = staffTaskMapper.selectList(
                new LambdaQueryWrapper<StaffTask>().eq(StaffTask::getCutSheetId, cutSheetId));
        if (tasks.isEmpty()) {
            core.setState(0);
            cutSheetCoreMapper.updateById(core);
            return;
        }

        int assignedTotal = tasks.stream().mapToInt(t -> t.getAccount() != null ? t.getAccount() : 0).sum();
        boolean allCompleted = tasks.stream().allMatch(t -> t.getStatus() != null && t.getStatus() == 2);

        int state;
        if (assignedTotal <= 0) {
            state = 0;
        } else if (allCompleted) {
            state = 3;
        } else {
            state = 2;
        }
        core.setState(state);
        cutSheetCoreMapper.updateById(core);
    }

    /** 本月/上月完成件数明细（用于对账结算） */
    @GetMapping("/my-stats")
    public Map<String, Object> myStats(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam String userId) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (loginUser == null) {
            res.put("code", 401);
            res.put("message", "请先登录");
            return res;
        }
        if (!authSessionService.isAdmin(loginUser) && !authSessionService.isSelf(loginUser, userId)) {
            res.put("code", 403);
            res.put("message", "仅可查看自己的统计");
            return res;
        }
        Staff staff = staffMapper.selectOne(new LambdaQueryWrapper<Staff>().eq(Staff::getUserId, userId));
        if (staff == null) {
            res.put("code", 200);
            res.put("thisMonth", monthStat(Collections.emptyList()));
            res.put("lastMonth", monthStat(Collections.emptyList()));
            return res;
        }
        YearMonth now = YearMonth.now();
        YearMonth last = now.minusMonths(1);
        List<StaffTask> thisList = completedTasksInMonth(staff.getId(), now);
        List<StaffTask> lastList = completedTasksInMonth(staff.getId(), last);
        res.put("code", 200);
        res.put("thisMonth", monthStat(thisList));
        res.put("lastMonth", monthStat(lastList));
        return res;
    }

    /**
     * 管理端：员工完成情况汇总（按日/按月）
     * 统计口径：
     * - 分配总件数：按裁单裁片日期(cut_sheet_core.cut_time)落在统计周期内
     * - 完成总件数：按 staff_task.completed_at 落在统计周期内且状态=已完成
     */
    @GetMapping("/admin-completion/summary")
    public Map<String, Object> adminCompletionSummary(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "day") String periodType,
            @RequestParam(required = false) String periodValue,
            @RequestParam(required = false) String groupNum,
            @RequestParam(required = false) Integer bedNumber,
            @RequestParam(required = false) String variantNumber) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isManagerOrAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员或员工管理员可查看员工完成情况");
            return res;
        }
        LocalDateTime[] range = resolveRange(periodType, periodValue);
        LocalDateTime start = range[0];
        LocalDateTime end = range[1];

        LambdaQueryWrapper<Staff> staffQ = new LambdaQueryWrapper<>();
        if (groupNum != null && !groupNum.isBlank()) {
            staffQ.eq(Staff::getGroupNum, groupNum.trim());
        }
        List<Staff> staffs = staffMapper.selectList(staffQ.orderByAsc(Staff::getWorkNum));
        if (staffs.isEmpty()) {
            res.put("code", 200);
            res.put("data", Collections.emptyList());
            res.put("totalAssignedPieces", 0);
            res.put("totalCompletedPieces", 0);
            return res;
        }
        Map<String, Staff> staffById = staffs.stream().collect(Collectors.toMap(Staff::getId, s -> s, (a, b) -> a));

        LambdaQueryWrapper<StaffTask> taskQ = new LambdaQueryWrapper<>();
        taskQ.in(StaffTask::getStaffId, staffById.keySet());
        if (bedNumber != null) taskQ.eq(StaffTask::getBedNumber, bedNumber);
        if (variantNumber != null && !variantNumber.isBlank()) taskQ.like(StaffTask::getVariantNumber, variantNumber.trim());
        List<StaffTask> tasks = staffTaskMapper.selectList(taskQ);
        if (tasks.isEmpty()) {
            res.put("code", 200);
            res.put("data", Collections.emptyList());
            res.put("totalAssignedPieces", 0);
            res.put("totalCompletedPieces", 0);
            return res;
        }

        Set<String> cutSheetIds = tasks.stream()
                .map(StaffTask::getCutSheetId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, CutSheetCore> coreById = cutSheetIds.isEmpty()
                ? Collections.emptyMap()
                : cutSheetCoreMapper.selectBatchIds(cutSheetIds).stream()
                .collect(Collectors.toMap(CutSheetCore::getId, c -> c, (a, b) -> a));

        Map<String, Integer> assignedByStaff = new HashMap<>();
        Map<String, Integer> completedByStaff = new HashMap<>();
        int totalAssigned = 0;
        int totalCompleted = 0;
        for (StaffTask t : tasks) {
            if (t.getStaffId() == null) continue;
            int account = t.getAccount() != null ? t.getAccount() : 0;
            CutSheetCore core = coreById.get(t.getCutSheetId());
            LocalDateTime cutTime = core != null ? core.getCutTime() : null;
            if (inRange(cutTime, start, end)) {
                assignedByStaff.merge(t.getStaffId(), account, Integer::sum);
                totalAssigned += account;
            }
            if (t.getStatus() != null && t.getStatus() == 2 && inRange(t.getCompletedAt(), start, end)) {
                completedByStaff.merge(t.getStaffId(), account, Integer::sum);
                totalCompleted += account;
            }
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Staff s : staffs) {
            int assigned = assignedByStaff.getOrDefault(s.getId(), 0);
            int completed = completedByStaff.getOrDefault(s.getId(), 0);
            if (assigned <= 0 && completed <= 0) continue;
            Map<String, Object> row = new HashMap<>();
            row.put("staffId", s.getId());
            row.put("workNum", s.getWorkNum());
            row.put("groupNum", s.getGroupNum());
            row.put("assignedTotalPieces", assigned);
            row.put("completedTotalPieces", completed);
            rows.add(row);
        }
        rows.sort(Comparator.comparing(m -> String.valueOf(m.getOrDefault("workNum", ""))));

        res.put("code", 200);
        res.put("data", rows);
        res.put("totalAssignedPieces", totalAssigned);
        res.put("totalCompletedPieces", totalCompleted);
        res.put("periodType", normalizePeriodType(periodType));
        res.put("periodValue", normalizedPeriodValue(periodType, periodValue));
        return res;
    }

    /**
     * 管理端：员工完成情况子页（按床货单位）
     * 记录按 "裁单ID+床号+款号" 聚合。
     */
    @GetMapping("/admin-completion/staff/{staffId}/details")
    public Map<String, Object> adminCompletionStaffDetails(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable String staffId,
            @RequestParam(defaultValue = "day") String periodType,
            @RequestParam(required = false) String periodValue,
            @RequestParam(required = false) Integer bedNumber,
            @RequestParam(required = false) String variantNumber) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isManagerOrAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员或员工管理员可查看员工完成明细");
            return res;
        }
        Staff staff = staffMapper.selectById(staffId);
        if (staff == null) {
            res.put("code", 404);
            res.put("message", "员工不存在");
            return res;
        }

        LocalDateTime[] range = resolveRange(periodType, periodValue);
        LocalDateTime start = range[0];
        LocalDateTime end = range[1];

        LambdaQueryWrapper<StaffTask> q = new LambdaQueryWrapper<>();
        q.eq(StaffTask::getStaffId, staffId);
        if (bedNumber != null) q.eq(StaffTask::getBedNumber, bedNumber);
        if (variantNumber != null && !variantNumber.isBlank()) q.like(StaffTask::getVariantNumber, variantNumber.trim());
        List<StaffTask> tasks = staffTaskMapper.selectList(q);
        if (tasks.isEmpty()) {
            res.put("code", 200);
            res.put("data", Collections.emptyList());
            res.put("staffId", staff.getId());
            res.put("workNum", staff.getWorkNum());
            return res;
        }

        Set<String> cutSheetIds = tasks.stream()
                .map(StaffTask::getCutSheetId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, CutSheetCore> coreById = cutSheetIds.isEmpty()
                ? Collections.emptyMap()
                : cutSheetCoreMapper.selectBatchIds(cutSheetIds).stream()
                .collect(Collectors.toMap(CutSheetCore::getId, c -> c, (a, b) -> a));

        Map<String, Map<String, Object>> grouped = new LinkedHashMap<>();
        for (StaffTask t : tasks) {
            CutSheetCore core = coreById.get(t.getCutSheetId());
            LocalDateTime cutTime = core != null ? core.getCutTime() : null;
            if (!inRange(cutTime, start, end)) continue;

            String key = (t.getCutSheetId() != null ? t.getCutSheetId() : "")
                    + "_" + (t.getBedNumber() != null ? t.getBedNumber() : 0)
                    + "_" + (t.getVariantNumber() != null ? t.getVariantNumber() : "");
            Map<String, Object> row = grouped.computeIfAbsent(key, k -> {
                Map<String, Object> m = new HashMap<>();
                m.put("cutSheetId", t.getCutSheetId());
                m.put("bedNumber", t.getBedNumber());
                m.put("variantNumber", t.getVariantNumber());
                m.put("assignedPieces", 0);
                m.put("status", 0);
                m.put("_totalTaskCount", 0);
                m.put("_completedTaskCount", 0);
                m.put("_hasInProgress", false);
                m.put("completedAt", null);
                return m;
            });
            int assignedPieces = ((Number) row.get("assignedPieces")).intValue() + (t.getAccount() != null ? t.getAccount() : 0);
            row.put("assignedPieces", assignedPieces);
            int totalTaskCount = ((Number) row.get("_totalTaskCount")).intValue() + 1;
            row.put("_totalTaskCount", totalTaskCount);
            Integer s = t.getStatus() != null ? t.getStatus() : 0;
            if (s == 2) {
                int completedTaskCount = ((Number) row.get("_completedTaskCount")).intValue() + 1;
                row.put("_completedTaskCount", completedTaskCount);
            } else if (s == 1) {
                row.put("_hasInProgress", true);
            }
            LocalDateTime prev = (LocalDateTime) row.get("completedAt");
            if (t.getCompletedAt() != null && (prev == null || t.getCompletedAt().isAfter(prev))) {
                row.put("completedAt", t.getCompletedAt());
            }
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> row : grouped.values()) {
            int totalTaskCount = ((Number) row.get("_totalTaskCount")).intValue();
            int completedTaskCount = ((Number) row.get("_completedTaskCount")).intValue();
            boolean hasInProgress = Boolean.TRUE.equals(row.get("_hasInProgress"));
            int status;
            if (totalTaskCount > 0 && completedTaskCount == totalTaskCount) {
                status = 2;
            } else if (hasInProgress) {
                status = 1;
            } else {
                status = 0;
            }
            row.put("status", status);
            row.remove("_totalTaskCount");
            row.remove("_completedTaskCount");
            row.remove("_hasInProgress");
            rows.add(row);
        }
        rows.sort((a, b) -> {
            int bedA = a.get("bedNumber") instanceof Number ? ((Number) a.get("bedNumber")).intValue() : 0;
            int bedB = b.get("bedNumber") instanceof Number ? ((Number) b.get("bedNumber")).intValue() : 0;
            if (bedA != bedB) return Integer.compare(bedB, bedA);
            String vA = String.valueOf(a.getOrDefault("variantNumber", ""));
            String vB = String.valueOf(b.getOrDefault("variantNumber", ""));
            return vA.compareTo(vB);
        });

        res.put("code", 200);
        res.put("data", rows);
        res.put("staffId", staff.getId());
        res.put("workNum", staff.getWorkNum());
        res.put("groupNum", staff.getGroupNum());
        res.put("periodType", normalizePeriodType(periodType));
        res.put("periodValue", normalizedPeriodValue(periodType, periodValue));
        return res;
    }

    /**
     * 管理端：统计概览（对齐旧版统计卡片）
     * - 上月已裁
     * - 本月已裁
     * - 本月完成（state=3）
     * - 本月未完成（state!=3）
     */
    @GetMapping("/admin-stats/overview")
    public Map<String, Object> adminStatsOverview(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String month) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isManagerOrAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员或员工管理员可查看统计数据");
            return res;
        }
        YearMonth currentMonth = parseYearMonthOrNow(month);
        YearMonth lastMonth = currentMonth.minusMonths(1);

        LocalDateTime queryStart = lastMonth.atDay(1).atStartOfDay();
        LocalDateTime queryEnd = currentMonth.plusMonths(1).atDay(1).atStartOfDay();
        List<CutSheetCore> cores = cutSheetCoreMapper.selectList(
                new LambdaQueryWrapper<CutSheetCore>()
                        .ge(CutSheetCore::getCutTime, queryStart)
                        .lt(CutSheetCore::getCutTime, queryEnd));

        int lastMonthCutPieces = 0;
        int currentMonthCutPieces = 0;
        int currentMonthCompletedPieces = 0;
        int currentMonthUncompletedPieces = 0;
        for (CutSheetCore core : cores) {
            if (core == null || core.getCutTime() == null) continue;
            int pieces = corePieces(core);
            YearMonth ym = YearMonth.from(core.getCutTime());
            if (lastMonth.equals(ym)) {
                lastMonthCutPieces += pieces;
            }
            if (currentMonth.equals(ym)) {
                currentMonthCutPieces += pieces;
                if (core.getState() != null && core.getState() == 3) {
                    currentMonthCompletedPieces += pieces;
                } else {
                    currentMonthUncompletedPieces += pieces;
                }
            }
        }

        double completionRate = currentMonthCutPieces <= 0
                ? 0D
                : (currentMonthCompletedPieces * 100.0 / currentMonthCutPieces);

        Map<String, Object> data = new HashMap<>();
        data.put("month", currentMonth.toString());
        data.put("lastMonth", lastMonth.toString());
        data.put("lastMonthCutPieces", lastMonthCutPieces);
        data.put("currentMonthCutPieces", currentMonthCutPieces);
        data.put("currentMonthCompletedPieces", currentMonthCompletedPieces);
        data.put("currentMonthUncompletedPieces", currentMonthUncompletedPieces);
        data.put("completionRate", Math.round(completionRate * 10) / 10.0);

        res.put("code", 200);
        res.put("data", data);
        return res;
    }

    /**
     * 管理端：趋势/排行统计
     * dimension:
     * - total：总体件数
     * - customer：客户排行
     * - variant：款号排行
     * period:
     * - 7d / 1m / 3m / 6m
     * view:
     * - trend / rank（仅 total 有意义）
     */
    @GetMapping("/admin-stats/trend")
    public Map<String, Object> adminStatsTrend(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(defaultValue = "total") String dimension,
            @RequestParam(defaultValue = "7d") String period,
            @RequestParam(defaultValue = "trend") String view) {
        Map<String, Object> res = new HashMap<>();
        User loginUser = authSessionService.authenticate(authorization);
        if (!authSessionService.isManagerOrAdmin(loginUser)) {
            res.put("code", 403);
            res.put("message", "仅管理员或员工管理员可查看统计数据");
            return res;
        }
        String d = normalizeDimension(dimension);
        String p = normalizePeriod(period);
        String v = normalizeView(view);
        if (!"total".equals(d)) {
            v = "rank";
        }

        Map<String, Object> data = new HashMap<>();
        data.put("dimension", d);
        data.put("period", p);
        data.put("view", v);

        if ("total".equals(d)) {
            buildTotalTrendData(data, p, v);
        } else {
            buildGroupedRankData(data, d, p);
        }

        res.put("code", 200);
        res.put("data", data);
        return res;
    }

    private List<StaffTask> completedTasksInMonth(String staffId, YearMonth month) {
        LocalDateTime start = month.atDay(1).atStartOfDay();
        LocalDateTime end = month.atEndOfMonth().atTime(23, 59, 59);
        return staffTaskMapper.selectList(
                new LambdaQueryWrapper<StaffTask>()
                        .eq(StaffTask::getStaffId, staffId)
                        .eq(StaffTask::getStatus, 2)
                        .ge(StaffTask::getCompletedAt, start)
                        .le(StaffTask::getCompletedAt, end)
                        .orderByAsc(StaffTask::getCompletedAt));
    }

    private Map<String, Object> monthStat(List<StaffTask> tasks) {
        int total = tasks.stream().mapToInt(t -> t.getAccount() != null ? t.getAccount() : 0).sum();
        List<Map<String, Object>> detail = tasks.stream().map(t -> {
            Map<String, Object> m = new HashMap<>();
            m.put("cutSheetId", t.getCutSheetId());
            m.put("variantNumber", t.getVariantNumber());
            m.put("bedNumber", t.getBedNumber());
            m.put("clothNumber", t.getClothNumber());
            m.put("account", t.getAccount());
            m.put("completedAt", t.getCompletedAt());
            return m;
        }).collect(Collectors.toList());
        Map<String, Object> out = new HashMap<>();
        out.put("totalPieces", total);
        out.put("detail", detail);
        return out;
    }

    private boolean canAccessTask(User loginUser, StaffTask task) {
        if (authSessionService.isAdmin(loginUser)) {
            return true;
        }
        if (loginUser == null || task == null || task.getStaffId() == null) {
            return false;
        }
        Staff self = staffMapper.selectOne(new LambdaQueryWrapper<Staff>().eq(Staff::getUserId, loginUser.getId()));
        return self != null && task.getStaffId().equals(self.getId());
    }

    private boolean inRange(LocalDateTime value, LocalDateTime start, LocalDateTime end) {
        return value != null && (value.isEqual(start) || value.isAfter(start)) && value.isBefore(end);
    }

    private String normalizePeriodType(String periodType) {
        return "month".equalsIgnoreCase(periodType) ? "month" : "day";
    }

    private String normalizedPeriodValue(String periodType, String periodValue) {
        if ("month".equalsIgnoreCase(periodType)) {
            YearMonth ym;
            try {
                ym = (periodValue != null && !periodValue.isBlank())
                        ? YearMonth.parse(periodValue.trim(), DateTimeFormatter.ofPattern("yyyy-MM"))
                        : YearMonth.now();
            } catch (Exception ignored) {
                ym = YearMonth.now();
            }
            return ym.toString();
        }
        LocalDate day;
        try {
            day = (periodValue != null && !periodValue.isBlank())
                    ? LocalDate.parse(periodValue.trim())
                    : LocalDate.now();
        } catch (Exception ignored) {
            day = LocalDate.now();
        }
        return day.toString();
    }

    private LocalDateTime[] resolveRange(String periodType, String periodValue) {
        if ("month".equalsIgnoreCase(periodType)) {
            YearMonth ym;
            try {
                ym = (periodValue != null && !periodValue.isBlank())
                        ? YearMonth.parse(periodValue.trim(), DateTimeFormatter.ofPattern("yyyy-MM"))
                        : YearMonth.now();
            } catch (Exception ignored) {
                ym = YearMonth.now();
            }
            return new LocalDateTime[]{ym.atDay(1).atStartOfDay(), ym.plusMonths(1).atDay(1).atStartOfDay()};
        }
        LocalDate day;
        try {
            day = (periodValue != null && !periodValue.isBlank())
                    ? LocalDate.parse(periodValue.trim())
                    : LocalDate.now();
        } catch (Exception ignored) {
            day = LocalDate.now();
        }
        return new LocalDateTime[]{day.atStartOfDay(), day.plusDays(1).atStartOfDay()};
    }

    private YearMonth parseYearMonthOrNow(String month) {
        try {
            if (month != null && !month.isBlank()) {
                return YearMonth.parse(month.trim(), DateTimeFormatter.ofPattern("yyyy-MM"));
            }
        } catch (Exception ignored) {
        }
        return YearMonth.now();
    }

    private int corePieces(CutSheetCore core) {
        if (core == null) return 0;
        if (core.getActualTotal() != null) return Math.max(0, core.getActualTotal());
        return core.getRequestedTotal() != null ? Math.max(0, core.getRequestedTotal()) : 0;
    }

    private String normalizeDimension(String dimension) {
        if ("customer".equalsIgnoreCase(dimension)) return "customer";
        if ("variant".equalsIgnoreCase(dimension)) return "variant";
        return "total";
    }

    private String normalizePeriod(String period) {
        if ("1m".equalsIgnoreCase(period)) return "1m";
        if ("3m".equalsIgnoreCase(period)) return "3m";
        if ("6m".equalsIgnoreCase(period)) return "6m";
        return "7d";
    }

    private String normalizeView(String view) {
        return "rank".equalsIgnoreCase(view) ? "rank" : "trend";
    }

    private void buildTotalTrendData(Map<String, Object> out, String period, String view) {
        List<String> labels = new ArrayList<>();
        List<Integer> values = new ArrayList<>();

        LocalDate today = LocalDate.now();
        if ("7d".equals(period) || "1m".equals(period)) {
            int days = "7d".equals(period) ? 7 : 30;
            LocalDate startDay = today.minusDays(days - 1L);
            LinkedHashMap<LocalDate, Integer> dayMap = new LinkedHashMap<>();
            for (int i = 0; i < days; i++) {
                LocalDate d = startDay.plusDays(i);
                dayMap.put(d, 0);
            }

            List<CutSheetCore> cores = cutSheetCoreMapper.selectList(
                    new LambdaQueryWrapper<CutSheetCore>()
                            .ge(CutSheetCore::getCutTime, startDay.atStartOfDay())
                            .lt(CutSheetCore::getCutTime, today.plusDays(1).atStartOfDay()));
            for (CutSheetCore core : cores) {
                if (core == null || core.getCutTime() == null) continue;
                LocalDate d = core.getCutTime().toLocalDate();
                if (!dayMap.containsKey(d)) continue;
                dayMap.put(d, dayMap.get(d) + corePieces(core));
            }

            List<Map.Entry<LocalDate, Integer>> entries = new ArrayList<>(dayMap.entrySet());
            if ("rank".equals(view)) {
                entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
            }
            for (Map.Entry<LocalDate, Integer> e : entries) {
                labels.add(e.getKey().format(DateTimeFormatter.ofPattern("M-d")));
                values.add(e.getValue());
            }
        } else {
            int months = "3m".equals(period) ? 3 : 6;
            YearMonth current = YearMonth.now();
            YearMonth startYm = current.minusMonths(months - 1L);

            LinkedHashMap<YearMonth, Integer> monthMap = new LinkedHashMap<>();
            for (int i = 0; i < months; i++) {
                YearMonth ym = startYm.plusMonths(i);
                monthMap.put(ym, 0);
            }

            List<CutSheetCore> cores = cutSheetCoreMapper.selectList(
                    new LambdaQueryWrapper<CutSheetCore>()
                            .ge(CutSheetCore::getCutTime, startYm.atDay(1).atStartOfDay())
                            .lt(CutSheetCore::getCutTime, current.plusMonths(1).atDay(1).atStartOfDay()));
            for (CutSheetCore core : cores) {
                if (core == null || core.getCutTime() == null) continue;
                YearMonth ym = YearMonth.from(core.getCutTime());
                if (!monthMap.containsKey(ym)) continue;
                monthMap.put(ym, monthMap.get(ym) + corePieces(core));
            }

            List<Map.Entry<YearMonth, Integer>> entries = new ArrayList<>(monthMap.entrySet());
            if ("rank".equals(view)) {
                entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
            }
            for (Map.Entry<YearMonth, Integer> e : entries) {
                labels.add(e.getKey().getMonthValue() + "月");
                values.add(e.getValue());
            }
        }

        out.put("labels", labels);
        out.put("values", values);
    }

    private void buildGroupedRankData(Map<String, Object> out, String dimension, String period) {
        LocalDate today = LocalDate.now();
        LocalDateTime start;
        if ("7d".equals(period)) {
            start = today.minusDays(6).atStartOfDay();
        } else if ("1m".equals(period)) {
            start = today.minusDays(29).atStartOfDay();
        } else if ("3m".equals(period)) {
            start = YearMonth.now().minusMonths(2).atDay(1).atStartOfDay();
        } else {
            start = YearMonth.now().minusMonths(5).atDay(1).atStartOfDay();
        }

        List<CutSheetCore> cores = cutSheetCoreMapper.selectList(
                new LambdaQueryWrapper<CutSheetCore>()
                        .ge(CutSheetCore::getCutTime, start)
                        .lt(CutSheetCore::getCutTime, today.plusDays(1).atStartOfDay()));
        Map<String, Integer> grouped = new HashMap<>();
        for (CutSheetCore core : cores) {
            if (core == null) continue;
            String key = "customer".equals(dimension)
                    ? (core.getCustomer() == null ? "" : core.getCustomer().trim())
                    : (core.getVariantNumber() == null ? "" : core.getVariantNumber().trim());
            if (key.isEmpty()) continue;
            grouped.merge(key, corePieces(core), Integer::sum);
        }

        List<Map.Entry<String, Integer>> sorted = grouped.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(10)
                .collect(Collectors.toList());
        List<String> labels = sorted.stream().map(Map.Entry::getKey).collect(Collectors.toList());
        List<Integer> values = sorted.stream().map(Map.Entry::getValue).collect(Collectors.toList());

        out.put("labels", labels);
        out.put("values", values);
    }
}
