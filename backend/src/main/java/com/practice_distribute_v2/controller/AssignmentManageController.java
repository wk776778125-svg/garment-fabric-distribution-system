package com.practice_distribute_v2.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.practice_distribute_v2.domain.CutSheetBundle;
import com.practice_distribute_v2.domain.CutSheetCore;
import com.practice_distribute_v2.domain.CutSheetCustomer;
import com.practice_distribute_v2.domain.Staff;
import com.practice_distribute_v2.domain.StaffTask;
import com.practice_distribute_v2.domain.StaffTaskItem;
import com.practice_distribute_v2.mapper.CutSheetBundleMapper;
import com.practice_distribute_v2.mapper.CutSheetCoreMapper;
import com.practice_distribute_v2.mapper.CutSheetCustomerMapper;
import com.practice_distribute_v2.mapper.StaffMapper;
import com.practice_distribute_v2.mapper.StaffTaskItemMapper;
import com.practice_distribute_v2.mapper.StaffTaskMapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/assign/cut-sheets")
public class AssignmentManageController {

    private final CutSheetCoreMapper cutSheetCoreMapper;
    private final CutSheetBundleMapper cutSheetBundleMapper;
    private final CutSheetCustomerMapper cutSheetCustomerMapper;
    private final StaffMapper staffMapper;
    private final StaffTaskMapper staffTaskMapper;
    private final StaffTaskItemMapper staffTaskItemMapper;

    public AssignmentManageController(CutSheetCoreMapper cutSheetCoreMapper,
                                      CutSheetBundleMapper cutSheetBundleMapper,
                                      CutSheetCustomerMapper cutSheetCustomerMapper,
                                      StaffMapper staffMapper,
                                      StaffTaskMapper staffTaskMapper,
                                      StaffTaskItemMapper staffTaskItemMapper) {
        this.cutSheetCoreMapper = cutSheetCoreMapper;
        this.cutSheetBundleMapper = cutSheetBundleMapper;
        this.cutSheetCustomerMapper = cutSheetCustomerMapper;
        this.staffMapper = staffMapper;
        this.staffTaskMapper = staffTaskMapper;
        this.staffTaskItemMapper = staffTaskItemMapper;
    }

    /**
     * 获取分配上下文：
     * - 裁单基础信息
     * - 扎货列表
     * - 员工列表（分组/能力）
     * - 当前已分配明细（若有）
     *
     * 前端“分配管理”页面不会自己重新查多个接口，而是从这里一次拿齐上下文。
     * 这样可以保证扎货剩余件数、同扎人数、员工分组等口径都由后端统一计算。
     */
    @GetMapping("/{id}/context")
    public Map<String, Object> context(@PathVariable String id) {
        Map<String, Object> res = new HashMap<>();
        CutSheetCore core = cutSheetCoreMapper.selectById(id);
        if (core == null) {
            res.put("code", 404);
            res.put("message", "裁单不存在");
            return res;
        }

        List<CutSheetBundle> bundles = cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>()
                        .eq(CutSheetBundle::getCutSheetId, id)
                        .orderByAsc(CutSheetBundle::getBundleNo));
        List<Staff> staffs = staffMapper.selectList(new LambdaQueryWrapper<Staff>().orderByAsc(Staff::getWorkNum));
        List<StaffTask> tasks = staffTaskMapper.selectList(
                new LambdaQueryWrapper<StaffTask>().eq(StaffTask::getCutSheetId, id));
        List<StaffTaskItem> items = staffTaskItemMapper.selectList(
                new LambdaQueryWrapper<StaffTaskItem>().eq(StaffTaskItem::getCutSheetId, id).orderByAsc(StaffTaskItem::getBundleNo));

        // staff_task_item 只记录某个任务分到某一扎多少件；
        // 需要先通过 staff_task_id 找到员工，才能还原“每扎被哪些员工分走”。
        Map<String, StaffTask> taskById = tasks.stream().collect(Collectors.toMap(StaffTask::getId, t -> t, (a, b) -> a));
        Map<Long, Map<String, Integer>> bundleAssignMap = new HashMap<>();
        for (StaffTaskItem item : items) {
            StaffTask task = taskById.get(item.getStaffTaskId());
            if (task == null || task.getStaffId() == null) continue;
            bundleAssignMap.computeIfAbsent(item.getBundleId(), k -> new LinkedHashMap<>())
                    .merge(task.getStaffId(), item.getPieces() != null ? item.getPieces() : 0, Integer::sum);
        }

        List<Map<String, Object>> bundleRows = new ArrayList<>();
        int totalPieces = 0;
        int totalAssigned = 0;
        int multiStaffBundleCount = 0;
        for (CutSheetBundle b : bundles) {
            int pieces = b.getPieces() != null ? b.getPieces() : 0;
            if (pieces <= 0) continue;
            totalPieces += pieces;
            Map<String, Integer> assigned = bundleAssignMap.getOrDefault(b.getId(), Collections.emptyMap());
            int assignedPieces = assigned.values().stream().mapToInt(v -> v != null ? v : 0).sum();
            // remainingPieces 给前端手动调整用：管理员减掉某员工件数后，可以看到该扎还剩多少没分配。
            int remaining = Math.max(0, pieces - assignedPieces);
            totalAssigned += Math.min(assignedPieces, pieces);
            if (assigned.size() > 1) multiStaffBundleCount++;

            List<Map<String, Object>> assignRows = new ArrayList<>();
            for (Map.Entry<String, Integer> e : assigned.entrySet()) {
                if (e.getValue() == null || e.getValue() <= 0) continue;
                Map<String, Object> ar = new HashMap<>();
                ar.put("staffId", e.getKey());
                ar.put("pieces", e.getValue());
                assignRows.add(ar);
            }

            Map<String, Object> row = new HashMap<>();
            row.put("bundleId", b.getId());
            row.put("bundleNo", b.getBundleNo());
            row.put("size", effectiveSize(b));
            row.put("originSize", b.getOriginSize());
            row.put("targetSize", b.getTargetSize());
            row.put("pieces", pieces);
            row.put("clothIndex", b.getClothIndex());
            row.put("customerId", b.getCustomerId());
            row.put("assignments", assignRows);
            row.put("assignedPieces", assignedPieces);
            row.put("remainingPieces", remaining);
            bundleRows.add(row);
        }

        List<Map<String, Object>> staffRows = staffs.stream().map(s -> {
            Map<String, Object> row = new HashMap<>();
            row.put("id", s.getId());
            row.put("username", s.getUsername());
            row.put("workNum", s.getWorkNum());
            row.put("groupNum", s.getGroupNum());
            row.put("capacityFactor", s.getCapacityFactor());
            return row;
        }).collect(Collectors.toList());

        Set<String> assignedStaffIds = tasks.stream()
                .map(StaffTask::getStaffId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        Map<String, Object> data = new HashMap<>();
        data.put("cutSheetId", core.getId());
        data.put("cutSheetState", core.getState());
        data.put("customer", core.getCustomer());
        data.put("variantNumber", core.getVariantNumber());
        data.put("bedNumber", core.getBedNumber());
        data.put("clothNumber", core.getClothNumber());
        data.put("totalPieces", totalPieces);
        data.put("totalAssignedPieces", totalAssigned);
        data.put("unassignedPieces", Math.max(0, totalPieces - totalAssigned));
        data.put("multiStaffBundleCount", multiStaffBundleCount);
        data.put("staffs", staffRows);
        data.put("bundles", bundleRows);
        data.put("assignedStaffIds", new ArrayList<>(assignedStaffIds));

        res.put("code", 200);
        res.put("data", data);
        return res;
    }

    /**
     * 手动提交分配结果：
     * - 支持同扎拆给多人（同扎必须同组）
     * - 必须一次完整分配
     * - 自动重建 staff_task / staff_task_item
     *
     * 提交接口只接受最终结果，不保存“预分配草稿”。
     * 这样管理员可以在前端反复调整，点提交时后端再做完整校验并一次性落库。
     */
    @PostMapping("/{id}/commit")
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> commit(@PathVariable String id, @RequestBody Map<String, Object> body) {
        Map<String, Object> res = new HashMap<>();
        CutSheetCore core = cutSheetCoreMapper.selectById(id);
        if (core == null) {
            res.put("code", 404);
            res.put("message", "裁单不存在");
            return res;
        }
        if (core.getState() != null && core.getState() != 0) {
            res.put("code", 400);
            res.put("message", "当前裁单状态不允许重新分配");
            return res;
        }

        List<CutSheetBundle> bundles = cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>()
                        .eq(CutSheetBundle::getCutSheetId, id)
                        .orderByAsc(CutSheetBundle::getBundleNo));
        if (bundles.isEmpty()) {
            res.put("code", 400);
            res.put("message", "请先生成扎货");
            return res;
        }
        // bundleById 用于校验前端提交的 bundleId 是否真实属于当前裁单。
        Map<Long, CutSheetBundle> bundleById = bundles.stream()
                .collect(Collectors.toMap(CutSheetBundle::getId, b -> b, (a, b) -> a));

        List<Staff> allStaffs = staffMapper.selectList(new LambdaQueryWrapper<Staff>());
        Set<String> validStaffIds = allStaffs.stream().map(Staff::getId).collect(Collectors.toSet());
        Map<String, String> staffGroupById = allStaffs.stream().collect(Collectors.toMap(
                Staff::getId,
                s -> s.getGroupNum() == null ? "未分组" : s.getGroupNum(),
                (a, b) -> a
        ));

        // 同一扎允许几个人共同分。默认 2 人，且如果多人同扎，必须属于同一分组。
        int maxSplitPeoplePerBundle = parsePositiveInt(body.get("maxSplitPeoplePerBundle"), 2);
        int allowedError = Math.max(0, parseInt(body.get("allowedError")) != null ? parseInt(body.get("allowedError")) : 0);

        List<Map<String, Object>> allocationRows = body.get("allocations") instanceof List
                ? (List<Map<String, Object>>) body.get("allocations")
                : Collections.emptyList();

        Map<Long, Map<String, Integer>> finalAlloc = new HashMap<>();
        for (Map<String, Object> row : allocationRows) {
            if (row == null) continue;
            Long bundleId = parseLong(row.get("bundleId"));
            if (bundleId == null || !bundleById.containsKey(bundleId)) {
                res.put("code", 400);
                res.put("message", "分配数据存在无效扎货");
                return res;
            }
            List<Map<String, Object>> assigns = row.get("assignments") instanceof List
                    ? (List<Map<String, Object>>) row.get("assignments")
                    : Collections.emptyList();
            Map<String, Integer> staffPieces = new LinkedHashMap<>();
            for (Map<String, Object> assign : assigns) {
                if (assign == null) continue;
                String staffId = assign.get("staffId") != null ? assign.get("staffId").toString() : null;
                Integer pieces = parseInt(assign.get("pieces"));
                if (staffId == null || staffId.isBlank() || pieces == null || pieces <= 0) continue;
                if (!validStaffIds.contains(staffId)) {
                    res.put("code", 400);
                    res.put("message", "分配数据存在无效员工");
                    return res;
                }
                staffPieces.merge(staffId, pieces, Integer::sum);
            }
            if (!staffPieces.isEmpty()) {
                if (maxSplitPeoplePerBundle > 0 && staffPieces.size() > maxSplitPeoplePerBundle) {
                    res.put("code", 400);
                    res.put("message", "扎号 " + bundleById.get(bundleId).getBundleNo() + " 超过同扎人数上限");
                    return res;
                }
                if (staffPieces.size() > 1) {
                    // 业务规则：同一扎货如果被多人共同分配，只能在同一组员工内拆分。
                    // 跨组同扎会导致后续取货和组内管理混乱，因此后端必须兜底拦截。
                    Set<String> groups = staffPieces.keySet().stream()
                            .map(sid -> staffGroupById.getOrDefault(sid, "未分组"))
                            .collect(Collectors.toSet());
                    if (groups.size() > 1) {
                        res.put("code", 400);
                        res.put("message", "扎号 " + bundleById.get(bundleId).getBundleNo() + " 存在跨组同扎分配");
                        return res;
                    }
                }
                finalAlloc.put(bundleId, staffPieces);
            }
        }

        int totalPieces = bundles.stream().mapToInt(b -> b.getPieces() != null ? b.getPieces() : 0).sum();
        int totalAssigned = 0;
        List<Map<String, Object>> bundleSummary = new ArrayList<>();
        for (CutSheetBundle b : bundles) {
            int pieces = b.getPieces() != null ? b.getPieces() : 0;
            Map<String, Integer> map = finalAlloc.getOrDefault(b.getId(), Collections.emptyMap());
            int assigned = map.values().stream().mapToInt(v -> v != null ? v : 0).sum();
            if (assigned > pieces) {
                res.put("code", 400);
                res.put("message", "扎号 " + b.getBundleNo() + " 分配件数超过该扎总件数");
                return res;
            }
            totalAssigned += assigned;
            Map<String, Object> row = new HashMap<>();
            row.put("bundleId", b.getId());
            row.put("bundleNo", b.getBundleNo());
            row.put("pieces", pieces);
            row.put("assignedPieces", assigned);
            row.put("remainingPieces", pieces - assigned);
            bundleSummary.add(row);
        }

        int remaining = Math.max(0, totalPieces - totalAssigned);
        if (remaining > 0) {
            res.put("code", 400);
            res.put("message", "还有 " + remaining + " 件未分配，请先补齐再提交");
            return res;
        }

        // 误差只用于返回前端展示和管理员判断，不再作为提交硬限制。
        // 现场更重要的是：整床货必须分完、同扎多人必须同组；超误差可以由管理员根据实际情况接受。
        Map<String, Integer> targetByStaff = new HashMap<>();
        if (body.get("targetByStaff") instanceof Map) {
            Map<?, ?> rawTargets = (Map<?, ?>) body.get("targetByStaff");
            for (Map.Entry<?, ?> e : rawTargets.entrySet()) {
                if (e.getKey() == null) continue;
                Integer tv = parseInt(e.getValue());
                if (tv == null || tv < 0) tv = 0;
                targetByStaff.put(e.getKey().toString(), tv);
            }
        }
        Set<String> selectedStaffIds = new LinkedHashSet<>();
        if (body.get("selectedStaffIds") instanceof List) {
            List<?> raw = (List<?>) body.get("selectedStaffIds");
            for (Object o : raw) {
                if (o == null) continue;
                String sid = o.toString();
                if (!sid.isBlank() && validStaffIds.contains(sid)) {
                    selectedStaffIds.add(sid);
                }
            }
        }

        Map<String, Integer> assignedByStaffForCheck = new HashMap<>();
        for (Map<String, Integer> map : finalAlloc.values()) {
            for (Map.Entry<String, Integer> e : map.entrySet()) {
                assignedByStaffForCheck.merge(e.getKey(), e.getValue(), Integer::sum);
            }
        }

        // 清理旧分配。
        // 当前规则下只有“未分配”裁单可提交分配，理论上不会有旧数据；
        // 这里保留删除动作，是为了防止异常数据或后续开放重新分配时产生重复任务。
        staffTaskItemMapper.delete(new LambdaQueryWrapper<StaffTaskItem>().eq(StaffTaskItem::getCutSheetId, id));
        staffTaskMapper.delete(new LambdaQueryWrapper<StaffTask>().eq(StaffTask::getCutSheetId, id));

        Map<Long, CutSheetCustomer> customerMap = cutSheetCustomerMapper.selectList(
                new LambdaQueryWrapper<CutSheetCustomer>().eq(CutSheetCustomer::getCutSheetId, id))
                .stream().collect(Collectors.toMap(CutSheetCustomer::getId, c -> c, (a, b) -> a));

        Map<String, StaffTask> taskMap = new HashMap<>();
        for (CutSheetBundle b : bundles) {
            Map<String, Integer> map = finalAlloc.getOrDefault(b.getId(), Collections.emptyMap());
            for (Map.Entry<String, Integer> e : map.entrySet()) {
                int pieces = e.getValue() != null ? e.getValue() : 0;
                if (pieces <= 0) continue;
                // 同一员工、同一客户裁单只创建一个 staff_task；
                // 多个扎货明细挂到 staff_task_item，方便员工端按一床货查看任务。
                StaffTask task = getOrCreateTaskForCustomer(taskMap, e.getKey(), b.getCustomerId(), core, customerMap);
                StaffTaskItem item = new StaffTaskItem();
                item.setStaffTaskId(task.getId());
                item.setCutSheetId(id);
                item.setCustomerId(b.getCustomerId());
                item.setBundleId(b.getId());
                item.setBundleNo(b.getBundleNo());
                item.setSize(effectiveSize(b));
                item.setPieces(pieces);
                item.setIsSplit(map.size() > 1);
                staffTaskItemMapper.insert(item);
                task.setAccount((task.getAccount() != null ? task.getAccount() : 0) + pieces);
            }
        }
        for (StaffTask t : taskMap.values()) {
            staffTaskMapper.updateById(t);
        }

        // 这里已强制完整分配，因此成功后状态置为 2（已分配完）。
        // 后续普通员工全部完成后，StaffTaskController 会自动回写为 3（已完成）。
        core.setState(totalAssigned <= 0 ? 0 : 2);
        cutSheetCoreMapper.updateById(core);

        Map<String, Integer> assignedByStaff = assignedByStaffForCheck;
        List<Map<String, Object>> staffSummary = new ArrayList<>();
        if (!assignedByStaff.isEmpty()) {
            for (Staff staff : staffMapper.selectBatchIds(assignedByStaff.keySet())) {
                Map<String, Object> row = new HashMap<>();
                row.put("staffId", staff.getId());
                row.put("username", staff.getUsername());
                row.put("assignedPieces", assignedByStaff.getOrDefault(staff.getId(), 0));
                staffSummary.add(row);
            }
        }

        Map<String, Object> data = new HashMap<>();
        data.put("cutSheetId", id);
        data.put("cutSheetState", core.getState());
        data.put("totalPieces", totalPieces);
        data.put("totalAssignedPieces", totalAssigned);
        data.put("unassignedPieces", remaining);
        data.put("bundleSummary", bundleSummary);
        data.put("staffSummary", staffSummary);

        res.put("code", 200);
        res.put("message", "分配已提交");
        res.put("data", data);
        return res;
    }

    private StaffTask getOrCreateTaskForCustomer(Map<String, StaffTask> taskMap,
                                                 String staffId,
                                                 Long customerId,
                                                 CutSheetCore core,
                                                 Map<Long, CutSheetCustomer> customerMap) {
        String key = staffId + "_" + (customerId != null ? customerId : 0);
        StaffTask existing = taskMap.get(key);
        if (existing != null) return existing;

        CutSheetCustomer customer = customerId != null ? customerMap.get(customerId) : null;
        StaffTask task = new StaffTask();
        task.setId(UUID.randomUUID().toString().replace("-", ""));
        task.setStaffId(staffId);
        task.setCutSheetId(core.getId());
        task.setCustomerId(customerId);
        task.setVariantNumber(core.getVariantNumber());
        task.setBedNumber(customer != null && customer.getBedNumber() != null ? customer.getBedNumber() : core.getBedNumber());
        task.setClothNumber(core.getClothNumber());
        task.setAccount(0);
        task.setStatus(0);
        staffTaskMapper.insert(task);
        taskMap.put(key, task);
        return task;
    }

    private int effectiveSize(CutSheetBundle b) {
        if (b.getTargetSize() != null && b.getTargetSize() > 0) return b.getTargetSize();
        if (b.getOriginSize() != null && b.getOriginSize() > 0) return b.getOriginSize();
        return b.getSize() != null ? b.getSize() : 0;
    }

    private Integer parseInt(Object value) {
        if (value == null) return null;
        try {
            return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(value.toString());
        } catch (Exception ignored) {
            return null;
        }
    }

    private Long parseLong(Object value) {
        if (value == null) return null;
        try {
            return value instanceof Number ? ((Number) value).longValue() : Long.parseLong(value.toString());
        } catch (Exception ignored) {
            return null;
        }
    }

    private int parsePositiveInt(Object value, int defaultValue) {
        Integer parsed = parseInt(value);
        return parsed != null && parsed > 0 ? parsed : defaultValue;
    }

}
