package com.practice_distribute_v2.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.practice_distribute_v2.domain.CutSheetBundle;
import com.practice_distribute_v2.domain.CutSheetCloth;
import com.practice_distribute_v2.domain.CutSheetCore;
import com.practice_distribute_v2.domain.CutSheetCustomer;
import com.practice_distribute_v2.domain.CutSheetCustomerDemand;
import com.practice_distribute_v2.domain.CutSheetDemand;
import com.practice_distribute_v2.domain.CutSheetSize;
import com.practice_distribute_v2.domain.Staff;
import com.practice_distribute_v2.domain.StaffTask;
import com.practice_distribute_v2.domain.StaffTaskItem;
import com.practice_distribute_v2.domain.User;
import com.practice_distribute_v2.dto.BundleItem;
import com.practice_distribute_v2.dto.CutSheetCreateRequest;
import com.practice_distribute_v2.dto.CutSheetDetailResponse;
import com.practice_distribute_v2.dto.CutSheetListItem;
import com.practice_distribute_v2.dto.BundleGenerateInput;
import com.practice_distribute_v2.dto.BundleGenerateOutput;
import com.practice_distribute_v2.dto.CutSheetSimpleResponse;
import com.practice_distribute_v2.mapper.CutSheetBundleMapper;
import com.practice_distribute_v2.mapper.CutSheetClothMapper;
import com.practice_distribute_v2.mapper.CutSheetCoreMapper;
import com.practice_distribute_v2.mapper.CutSheetCustomerDemandMapper;
import com.practice_distribute_v2.mapper.CutSheetCustomerMapper;
import com.practice_distribute_v2.mapper.CutSheetDemandMapper;
import com.practice_distribute_v2.mapper.CutSheetSizeMapper;
import com.practice_distribute_v2.mapper.StaffMapper;
import com.practice_distribute_v2.mapper.StaffTaskItemMapper;
import com.practice_distribute_v2.mapper.StaffTaskMapper;
import com.practice_distribute_v2.security.AuthSessionService;
import com.practice_distribute_v2.service.BundleGenerateService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/cut-sheets")
public class CutSheetController {
    private static final Logger log = LoggerFactory.getLogger(CutSheetController.class);

    /**
     * 床号在“同一个月份内唯一”，且允许用户不填床号自动自增。
     * 这里用一个简单进程内锁，避免同一服务进程内两次创建同时计算到相同 nextBedNumber。
     * 如果以后多实例部署，还需要把这个约束下沉到数据库唯一索引或分布式锁。
     */
    private final Object bedNumberLock = new Object();

    private final CutSheetCoreMapper cutSheetCoreMapper;
    private final CutSheetDemandMapper cutSheetDemandMapper;
    private final CutSheetCustomerMapper cutSheetCustomerMapper;
    private final CutSheetCustomerDemandMapper cutSheetCustomerDemandMapper;
    private final CutSheetSizeMapper cutSheetSizeMapper;
    private final CutSheetClothMapper cutSheetClothMapper;
    private final CutSheetBundleMapper cutSheetBundleMapper;
    private final StaffMapper staffMapper;
    private final StaffTaskMapper staffTaskMapper;
    private final StaffTaskItemMapper staffTaskItemMapper;
    private final BundleGenerateService bundleGenerateService;
    private final AuthSessionService authSessionService;

    public CutSheetController(CutSheetCoreMapper cutSheetCoreMapper,
                              CutSheetDemandMapper cutSheetDemandMapper,
                              CutSheetCustomerMapper cutSheetCustomerMapper,
                              CutSheetCustomerDemandMapper cutSheetCustomerDemandMapper,
                              CutSheetSizeMapper cutSheetSizeMapper,
                              CutSheetClothMapper cutSheetClothMapper,
                              CutSheetBundleMapper cutSheetBundleMapper,
                              StaffMapper staffMapper,
                              StaffTaskMapper staffTaskMapper,
                              StaffTaskItemMapper staffTaskItemMapper,
                              BundleGenerateService bundleGenerateService,
                              AuthSessionService authSessionService) {
        this.cutSheetCoreMapper = cutSheetCoreMapper;
        this.cutSheetDemandMapper = cutSheetDemandMapper;
        this.cutSheetCustomerMapper = cutSheetCustomerMapper;
        this.cutSheetCustomerDemandMapper = cutSheetCustomerDemandMapper;
        this.cutSheetSizeMapper = cutSheetSizeMapper;
        this.cutSheetClothMapper = cutSheetClothMapper;
        this.cutSheetBundleMapper = cutSheetBundleMapper;
        this.staffMapper = staffMapper;
        this.staffTaskMapper = staffTaskMapper;
        this.staffTaskItemMapper = staffTaskItemMapper;
        this.bundleGenerateService = bundleGenerateService;
        this.authSessionService = authSessionService;
    }

    @PostMapping
    @Transactional
    public Map<String, Object> create(@RequestBody CutSheetCreateRequest request) {
        Map<String, Object> res = new HashMap<>();
        try {
            CutSheetCore core = createCutSheetInternal(request);

            CutSheetSimpleResponse data = buildCreateResponse(core, request);

            res.put("code", 200);
            res.put("message", "裁单创建成功");
            res.put("data", data);
        } catch (IllegalArgumentException e) {
            res.put("code", 400);
            res.put("message", e.getMessage());
        }
        return res;
    }

    /**
     * 创建裁单并立即生成扎货：任一步失败都回滚，避免留下半成品裁单。
     *
     * 前端录入裁单时优先调用这个接口，而不是先 create 再 generate。
     * 这样如果算法判断改码不合法、数据库写入失败等，事务会整体回滚。
     */
    @PostMapping("/create-and-generate")
    @Transactional
    public Map<String, Object> createAndGenerate(@RequestBody CutSheetCreateRequest request) {
        Map<String, Object> res = new HashMap<>();
        try {
            List<CutSheetCreateRequest.CustomerItem> customers = normalizeCustomers(request);
            if (customers.size() > 1) {
                // 多客户同床：算法用总需求生成整床货，再按客户拆成多个独立裁单展示。
                // 注意每个客户有独立床号和款号，但布号、布层和扎货来源相同。
                List<CutSheetCore> cores = createMultiCustomerCutSheetsAndGenerate(request, customers);
                res.put("code", 200);
                res.put("message", "多客户裁单创建并生成扎货成功");
                Map<String, Object> data = new HashMap<>();
                data.put("id", cores.get(0).getId());
                data.put("ids", cores.stream().map(CutSheetCore::getId).collect(Collectors.toList()));
                data.put("count", cores.size());
                res.put("data", data);
                return res;
            }

            CutSheetCore core = createCutSheetInternal(request);
            generateBundlesInternal(core.getId(), request.getMergeSmallThreshold());

            CutSheetCore refreshed = cutSheetCoreMapper.selectById(core.getId());
            res.put("code", 200);
            res.put("message", "裁单创建并生成扎货成功");
            res.put("data", buildCreateResponse(refreshed != null ? refreshed : core, request));
            return res;
        } catch (IllegalArgumentException | IllegalStateException e) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            res.put("code", 400);
            res.put("message", "你录入的裁单信息有问题：" + e.getMessage());
            return res;
        } catch (RuntimeException e) {
            log.error("创建并生成裁单失败", e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            res.put("code", 500);
            res.put("message", "裁单创建失败，请稍后重试");
            return res;
        }
    }

    /**
     * 生成扎货明细：从 DB 组输入 → 调 BundleGenerateService 算结果 → 落库并回写总件数/各尺码实际件数。
     * 请求体可选：{ "mergeSmallThreshold": 2 } 表示件数≤2的扎合并到同布同尺码的大扎。
     */
    @PostMapping("/{id}/generate")
    @Transactional
    public Map<String, Object> generate(@PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> res = new HashMap<>();
        try {
            Integer threshold = extractMergeThreshold(body);
            generateBundlesInternal(id, threshold);

            res.put("code", 200);
            res.put("message", "扎货已生成");
            return res;
        } catch (IllegalArgumentException | IllegalStateException e) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            res.put("code", 400);
            // 统一对前端的提示语
            res.put("message", "你录入的裁单信息有问题：" + e.getMessage());
            return res;
        }
    }

    /** 分配裁单：将未分配裁单的扎货按员工平均分配，创建 staff_task 与 staff_task_item，裁单状态改为已分配完 */
    @PostMapping("/{id}/assign")
    @SuppressWarnings("unchecked")
    public Map<String, Object> assign(@PathVariable String id, @RequestBody Map<String, Object> body) {
        Map<String, Object> res = new HashMap<>();
        CutSheetCore core = cutSheetCoreMapper.selectById(id);
        if (core == null) {
            res.put("code", 404);
            res.put("message", "裁单不存在");
            return res;
        }
        if (core.getState() != null && core.getState() != 0) {
            res.put("code", 400);
            res.put("message", "仅未分配的裁单可分配");
            return res;
        }
        List<String> staffIds = (List<String>) body.get("staffIds");
        if (staffIds == null || staffIds.isEmpty()) {
            res.put("code", 400);
            res.put("message", "请选择至少一名员工");
            return res;
        }
        List<CutSheetBundle> bundles = cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, id).orderByAsc(CutSheetBundle::getBundleNo));
        if (bundles.isEmpty()) {
            res.put("code", 400);
            res.put("message", "请先生成裁单扎货再分配");
            return res;
        }
        Map<Long, CutSheetCustomer> customerMap = cutSheetCustomerMapper.selectList(
                new LambdaQueryWrapper<CutSheetCustomer>().eq(CutSheetCustomer::getCutSheetId, id))
                .stream()
                .collect(Collectors.toMap(CutSheetCustomer::getId, c -> c));
        Map<String, StaffTask> taskMap = new HashMap<>();
        Set<String> validStaffIds = new LinkedHashSet<>();
        for (String sid : staffIds) {
            Staff staff = staffMapper.selectById(sid);
            if (staff != null) {
                validStaffIds.add(sid);
            }
        }
        if (validStaffIds.isEmpty()) {
            res.put("code", 400);
            res.put("message", "未找到可分配员工");
            return res;
        }
        int n = validStaffIds.size();
        for (CutSheetBundle b : bundles) {
            int pieces = b.getPieces() != null ? b.getPieces() : 0;
            if (pieces <= 0) continue;
            int base = pieces / n;
            int rem = pieces % n;
            int idx = 0;
            for (String sid : validStaffIds) {
                int p = base + (idx < rem ? 1 : 0);
                idx++;
                if (p <= 0) continue;
                StaffTask task = getOrCreateTaskForCustomer(taskMap, sid, b.getCustomerId(), core, customerMap);
                StaffTaskItem item = new StaffTaskItem();
                item.setStaffTaskId(task.getId());
                item.setCutSheetId(id);
                item.setCustomerId(b.getCustomerId());
                item.setBundleId(b.getId());
                item.setBundleNo(b.getBundleNo());
                item.setSize((b.getTargetSize() != null && b.getTargetSize() > 0)
                        ? b.getTargetSize()
                        : (b.getOriginSize() != null ? b.getOriginSize() : b.getSize()));
                item.setPieces(p);
                item.setIsSplit(b.getIsSplit() != null && b.getIsSplit());
                staffTaskItemMapper.insert(item);
                task.setAccount((task.getAccount() != null ? task.getAccount() : 0) + p);
            }
        }
        for (StaffTask t : taskMap.values()) {
            staffTaskMapper.updateById(t);
        }
        core.setState(2);
        cutSheetCoreMapper.updateById(core);
        res.put("code", 200);
        res.put("message", "分配成功");
        return res;
    }

    private StaffTask getOrCreateTaskForCustomer(Map<String, StaffTask> taskMap,
                                                 String staffId,
                                                 Long customerId,
                                                 CutSheetCore core,
                                                 Map<Long, CutSheetCustomer> customerMap) {
        String key = staffId + "_" + (customerId != null ? customerId : 0);
        StaffTask existing = taskMap.get(key);
        if (existing != null) {
            return existing;
        }
        CutSheetCustomer customer = customerId != null ? customerMap.get(customerId) : null;
        String taskId = UUID.randomUUID().toString().replace("-", "");
        StaffTask task = new StaffTask();
        task.setId(taskId);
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

    /**
     * 本月下一个床号（每月归零，默认自增用）。
     * 前端可以用它做提示，但真正创建时仍以后端 assignBedNumbersForMonth 为准，
     * 因为用户可能打开页面后过一会儿才提交，期间床号可能已经被别人占用。
     */
    @GetMapping("/next-bed-number")
    public Map<String, Object> nextBedNumber(
            @RequestParam(required = false) String month) {
        Map<String, Object> res = new HashMap<>();
        int next = computeNextBedNumber(month);
        res.put("code", 200);
        res.put("bedNumber", next);
        return res;
    }

    /** 裁单列表（分页，支持款号/布号/床号搜索、按日/月筛选） */
    @GetMapping
    public Map<String, Object> list(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) Integer state,
            @RequestParam(required = false) String variantNumber,
            @RequestParam(required = false) String clothNumber,
            @RequestParam(required = false) Integer bedNumber,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo) {
        Map<String, Object> res = new HashMap<>();
        LambdaQueryWrapper<CutSheetCore> q = new LambdaQueryWrapper<>();
        q.orderByDesc(CutSheetCore::getCutTime);
        if (state != null) q.eq(CutSheetCore::getState, state);
        if (variantNumber != null && !variantNumber.isBlank()) {
            q.like(CutSheetCore::getVariantNumber, variantNumber.trim());
        }
        if (clothNumber != null && !clothNumber.isBlank()) {
            q.like(CutSheetCore::getClothNumber, clothNumber.trim());
        }
        if (bedNumber != null) {
            q.eq(CutSheetCore::getBedNumber, bedNumber);
        }
        if (dateFrom != null && !dateFrom.isBlank()) {
            LocalDateTime start = parseDateToStartOfDay(dateFrom);
            if (start != null) q.ge(CutSheetCore::getCutTime, start);
        }
        if (dateTo != null && !dateTo.isBlank()) {
            LocalDateTime end = parseDateToEndOfDay(dateTo);
            if (end != null) q.le(CutSheetCore::getCutTime, end);
        }
        IPage<CutSheetCore> p = cutSheetCoreMapper.selectPage(new Page<>(page, size), q);
        List<CutSheetListItem> list = p.getRecords().stream().map(c -> {
            CutSheetListItem item = new CutSheetListItem();
            item.setId(c.getId());
            item.setCustomer(c.getCustomer());
            item.setVariantNumber(c.getVariantNumber());
            item.setBedNumber(c.getBedNumber());
            item.setClothNumber(c.getClothNumber());
            item.setRequestedTotal(c.getRequestedTotal());
            item.setActualTotal(c.getActualTotal());
            item.setCutTime(c.getCutTime());
            item.setState(c.getState());
            return item;
        }).collect(Collectors.toList());
        Map<String, Object> data = new HashMap<>();
        data.put("records", list);
        data.put("total", p.getTotal());
        data.put("current", p.getCurrent());
        data.put("size", p.getSize());
        res.put("code", 200);
        res.put("data", data);
        return res;
    }

    /** 删除裁单：未分配可删；已分配时仅管理员可删（依据 token 中角色） */
    @DeleteMapping("/{id}")
    public Map<String, Object> delete(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Map<String, Object> res = new HashMap<>();
        CutSheetCore core = cutSheetCoreMapper.selectById(id);
        if (core == null) {
            res.put("code", 404);
            res.put("message", "裁单不存在");
            return res;
        }
        if (core.getState() != null && core.getState() != 0) {
            User loginUser = authSessionService.authenticate(authorization);
            if (!authSessionService.isAdmin(loginUser)) {
                res.put("code", 400);
                res.put("message", "仅未分配的裁单可删除，或使用管理员登录后删除");
                return res;
            }
        }
        deleteCutSheetCascade(id);
        res.put("code", 200);
        res.put("message", "删除成功");
        return res;
    }

    /** 单字段修改（PATCH，仅更新传入的字段） */
    @PatchMapping("/{id}")
    public Map<String, Object> patch(
            @PathVariable String id,
            @RequestBody Map<String, Object> body) {
        Map<String, Object> res = new HashMap<>();
        CutSheetCore core = cutSheetCoreMapper.selectById(id);
        if (core == null) {
            res.put("code", 404);
            res.put("message", "裁单不存在");
            return res;
        }
        if (body == null || body.isEmpty()) {
            res.put("code", 400);
            res.put("message", "没有可修改内容");
            return res;
        }
        boolean hasAssignedTasks = hasAssignedTasks(id);
        if (hasAssignedTasks && containsLockedBusinessFields(body)) {
            res.put("code", 400);
            res.put("message", "该裁单已进入分配流程，核心字段不可修改");
            return res;
        }
        if (body.get("state") != null) {
            Integer targetState = parsePatchState(body.get("state"));
            if (targetState == null || (targetState != 0 && targetState != 2 && targetState != 3)) {
                res.put("code", 400);
                res.put("message", "状态仅支持 0未分配 / 2已分配完 / 3已完成");
                return res;
            }
            int factualState = resolveStateByTasks(id);
            if (targetState != factualState) {
                res.put("code", 400);
                res.put("message", "状态需与实际分配/完成一致，当前应为「" + stateText(factualState) + "」");
                return res;
            }
            core.setState(factualState);
        }
        if (body.get("customer") != null) core.setCustomer(body.get("customer").toString().trim());
        if (body.get("variantNumber") != null) core.setVariantNumber(body.get("variantNumber").toString().trim());
        if (body.get("bedNumber") != null) core.setBedNumber(Integer.valueOf(body.get("bedNumber").toString()));
        if (body.get("clothNumber") != null) core.setClothNumber(body.get("clothNumber").toString().trim());
        if (body.get("requestedTotal") != null) core.setRequestedTotal(Integer.valueOf(body.get("requestedTotal").toString()));
        if (body.get("actualTotal") != null) core.setActualTotal(Integer.valueOf(body.get("actualTotal").toString()));
        if (body.containsKey("remarks")) {
            String r = body.get("remarks") == null ? null : body.get("remarks").toString().trim();
            core.setRemarks(r == null || r.isEmpty() ? null : r);
        }
        cutSheetCoreMapper.updateById(core);
        res.put("code", 200);
        res.put("message", "修改成功");
        return res;
    }

    private boolean hasAssignedTasks(String cutSheetId) {
        return staffTaskMapper.selectCount(
                new LambdaQueryWrapper<StaffTask>().eq(StaffTask::getCutSheetId, cutSheetId)
        ) > 0;
    }

    private boolean containsLockedBusinessFields(Map<String, Object> body) {
        return body.containsKey("customer")
                || body.containsKey("variantNumber")
                || body.containsKey("bedNumber")
                || body.containsKey("clothNumber")
                || body.containsKey("requestedTotal")
                || body.containsKey("actualTotal");
    }

    private Integer parsePatchState(Object raw) {
        try {
            return Integer.valueOf(raw.toString());
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 状态统一口径：
     * 0 未分配：无任务，或任务总件数为0
     * 2 已分配完：有任务且未全部完成
     * 3 已完成：有任务且全部任务完成
     */
    private int resolveStateByTasks(String cutSheetId) {
        List<StaffTask> tasks = staffTaskMapper.selectList(
                new LambdaQueryWrapper<StaffTask>().eq(StaffTask::getCutSheetId, cutSheetId));
        if (tasks == null || tasks.isEmpty()) return 0;

        int assignedTotal = tasks.stream()
                .mapToInt(t -> t.getAccount() != null ? t.getAccount() : 0)
                .sum();
        if (assignedTotal <= 0) return 0;

        boolean allCompleted = tasks.stream()
                .allMatch(t -> t.getStatus() != null && t.getStatus() == 2);
        return allCompleted ? 3 : 2;
    }

    private String stateText(int state) {
        if (state == 0) return "未分配";
        if (state == 2) return "已分配完";
        if (state == 3) return "已完成";
        return "未知";
    }

    /** 修改裁单（仅未分配可改） */
    @PutMapping("/{id}")
    @Transactional
    public Map<String, Object> update(@PathVariable String id, @RequestBody CutSheetCreateRequest request) {
        return updateInternal(id, request, false);
    }

    /** 修改裁单并立即重新生成扎货：任一步失败都回滚，避免编辑后留下半成品。 */
    @PutMapping("/{id}/update-and-generate")
    @Transactional
    public Map<String, Object> updateAndGenerate(@PathVariable String id, @RequestBody CutSheetCreateRequest request) {
        return updateInternal(id, request, true);
    }

    private Map<String, Object> updateInternal(String id, CutSheetCreateRequest request, boolean regenerateBundles) {
        Map<String, Object> res = new HashMap<>();
        CutSheetCore core = cutSheetCoreMapper.selectById(id);
        if (core == null) {
            res.put("code", 404);
            res.put("message", "裁单不存在");
            return res;
        }
        if (core.getState() != null && core.getState() != 0) {
            res.put("code", 400);
            res.put("message", "仅未分配的裁单可修改");
            return res;
        }
        try {
            validateCreateRequest(request);
            List<CutSheetCreateRequest.CustomerItem> customers = normalizeCustomers(request);
            synchronized (bedNumberLock) {
                assignBedNumbersForMonth(customers, core.getCutTime(), id);
            }

            int requestedTotal = request.getSizes().stream()
                    .mapToInt(s -> s.getRequestedQty() != null ? s.getRequestedQty() : 0)
                    .sum();
            int actualTotal = request.getSizes().stream()
                    .mapToInt(s -> s.getActualQty() != null ? s.getActualQty() : (s.getRequestedQty() != null ? s.getRequestedQty() : 0))
                    .sum();

            cutSheetDemandMapper.delete(new LambdaQueryWrapper<CutSheetDemand>().eq(CutSheetDemand::getCutSheetId, id));
            cutSheetCustomerDemandMapper.delete(new LambdaQueryWrapper<CutSheetCustomerDemand>().eq(CutSheetCustomerDemand::getCutSheetId, id));
            cutSheetCustomerMapper.delete(new LambdaQueryWrapper<CutSheetCustomer>().eq(CutSheetCustomer::getCutSheetId, id));
            cutSheetSizeMapper.delete(new LambdaQueryWrapper<CutSheetSize>().eq(CutSheetSize::getCutSheetId, id));
            cutSheetClothMapper.delete(new LambdaQueryWrapper<CutSheetCloth>().eq(CutSheetCloth::getCutSheetId, id));
            cutSheetBundleMapper.delete(new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, id));

            core.setCustomer(buildCoreCustomerName(customers));
            core.setVariantNumber(resolveVariantNumber(request, customers.get(0)));
            core.setBedNumber(customers.get(0).getBedNumber());
            core.setClothNumber(request.getClothNumber().trim());
            core.setRequestedTotal(requestedTotal);
            core.setActualTotal(actualTotal);
            cutSheetCoreMapper.updateById(core);

            insertCutSheetChildren(id, request, customers);
            if (regenerateBundles) {
                generateBundlesInternal(id, request.getMergeSmallThreshold());
            }

            res.put("code", 200);
            res.put("message", regenerateBundles ? "修改并生成扎货成功" : "修改成功");
        } catch (IllegalArgumentException | IllegalStateException e) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            res.put("code", 400);
            res.put("message", e.getMessage());
        } catch (RuntimeException e) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            res.put("code", 500);
            res.put("message", regenerateBundles ? "修改并生成扎货失败，请稍后重试" : "修改失败，请稍后重试");
        }
        return res;
    }

    /** 裁单详情（含扎货，用于展示） */
    @GetMapping("/{id}")
    public Map<String, Object> getDetail(@PathVariable String id) {
        Map<String, Object> res = new HashMap<>();
        CutSheetCore core = cutSheetCoreMapper.selectById(id);
        if (core == null) {
            res.put("code", 404);
            res.put("message", "裁单不存在");
            return res;
        }
        CutSheetDetailResponse detail = new CutSheetDetailResponse();
        detail.setId(core.getId());
        detail.setCustomer(core.getCustomer());
        detail.setVariantNumber(core.getVariantNumber());
        detail.setBedNumber(core.getBedNumber());
        detail.setClothNumber(core.getClothNumber());
        detail.setRequestedTotal(core.getRequestedTotal());
        detail.setActualTotal(core.getActualTotal());
        detail.setCutTime(core.getCutTime());
        detail.setState(core.getState());
        detail.setRemarks(core.getRemarks());
        detail.setCustomers(loadCustomerItems(id));

        List<CutSheetDemand> demands = cutSheetDemandMapper.selectList(
                new LambdaQueryWrapper<CutSheetDemand>().eq(CutSheetDemand::getCutSheetId, id));
        detail.setDemands(demands.stream().map(d -> {
            CutSheetCreateRequest.DemandItem item = new CutSheetCreateRequest.DemandItem();
            item.setSize(d.getSize());
            item.setDemandQty(d.getDemandQty());
            item.setDemandRatio(d.getDemandRatio());
            return item;
        }).collect(Collectors.toList()));

        List<CutSheetSize> sizes = cutSheetSizeMapper.selectList(
                new LambdaQueryWrapper<CutSheetSize>().eq(CutSheetSize::getCutSheetId, id));

        // 按扎货汇总实际件数（优先于 DB，保证与扎货明细一致）
        Map<Integer, Integer> actualBySizeFromBundles = new HashMap<>();
        int totalFromBundles = 0;
        for (CutSheetBundle b : cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, id))) {
            int pieces = (b.getPieces() != null && b.getPieces() > 0) ? b.getPieces() : 0;
            if (pieces <= 0) continue;
            // 改码后有效尺码：有 targetSize 则用 targetSize，否则用 originSize
            int effectiveSize = (b.getTargetSize() != null && b.getTargetSize() > 0) ? b.getTargetSize() : (b.getOriginSize() != null ? b.getOriginSize() : (b.getSize() != null ? b.getSize() : 0));
            actualBySizeFromBundles.merge(effectiveSize, pieces, Integer::sum);
            totalFromBundles += pieces;
        }
        int actualTotalForDetail = totalFromBundles > 0 ? totalFromBundles : (core.getActualTotal() != null ? core.getActualTotal() : 0);

        // 计算预期件数（来自需求）
        double sumDemandBase = 0.0;
        Map<Integer, Integer> expectedBySize = new HashMap<>();
        if (demands != null && !demands.isEmpty()) {
            for (CutSheetDemand d : demands) {
                if (d.getSize() == null) continue;
                double base = 0.0;
                if (d.getDemandQty() != null && d.getDemandQty().compareTo(BigDecimal.ZERO) > 0) {
                    base = d.getDemandQty().doubleValue();
                } else if (d.getDemandRatio() != null && d.getDemandRatio().compareTo(BigDecimal.ZERO) > 0) {
                    base = d.getDemandRatio().doubleValue();
                }
                if (base > 0) {
                    sumDemandBase += base;
                    if (d.getDemandQty() != null && d.getDemandQty().compareTo(BigDecimal.ZERO) > 0) {
                        expectedBySize.put(d.getSize(), d.getDemandQty().intValue());
                    }
                }
            }
            if (sumDemandBase > 0 && actualTotalForDetail > 0) {
                for (CutSheetDemand d : demands) {
                    if (d.getSize() == null || expectedBySize.containsKey(d.getSize())) continue;
                    if (d.getDemandRatio() != null && d.getDemandRatio().compareTo(BigDecimal.ZERO) > 0) {
                        int expected = (int) Math.round(actualTotalForDetail * d.getDemandRatio().doubleValue() / sumDemandBase);
                        expectedBySize.put(d.getSize(), expected);
                    }
                }
            }
        }

        final Map<Integer, Integer> actualMap = actualBySizeFromBundles;
        final Map<Integer, Integer> expectedMap = expectedBySize;
        detail.setSizes(sizes.stream().map(s -> {
            CutSheetCreateRequest.SizeItem item = new CutSheetCreateRequest.SizeItem();
            item.setSize(s.getSize());
            item.setRequestedQty(s.getRequestedQty());
            item.setActualQty(actualMap.containsKey(s.getSize()) ? actualMap.get(s.getSize()) : s.getActualQty());
            item.setExpectedQty(expectedMap.get(s.getSize()));
            return item;
        }).collect(Collectors.toList()));

        if (totalFromBundles > 0) {
            detail.setActualTotal(totalFromBundles);
        }

        List<CutSheetCloth> cloths = cutSheetClothMapper.selectList(
                new LambdaQueryWrapper<CutSheetCloth>().eq(CutSheetCloth::getCutSheetId, id));
        detail.setCloths(cloths.stream().map(c -> {
            CutSheetCreateRequest.ClothItem item = new CutSheetCreateRequest.ClothItem();
            item.setClothIndex(c.getClothIndex());
            item.setPlannedPieces(c.getPlannedPieces());
            return item;
        }).collect(Collectors.toList()));

        // 按扎号排序，保证按尺码查看时 12,16,17 等顺序正确
        List<CutSheetBundle> bundles = cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, id).orderByAsc(CutSheetBundle::getBundleNo));
        detail.setBundles(bundles.stream().map(b -> {
            BundleItem bi = new BundleItem();
            bi.setCustomerId(b.getCustomerId());
            bi.setBundleNo(b.getBundleNo());
            // size 字段用于兼容旧前端：优先 targetSize，否则 originSize，否则 fallback 到 size
            Integer originSize = b.getOriginSize() != null ? b.getOriginSize() : b.getSize();
            Integer targetSize = b.getTargetSize();
            bi.setOriginSize(originSize);
            bi.setTargetSize(targetSize);
            bi.setSize(targetSize != null ? targetSize : originSize);
            bi.setPieces(b.getPieces());
            bi.setClothIndex(b.getClothIndex());
            return bi;
        }).collect(Collectors.toList()));

        res.put("code", 200);
        res.put("data", detail);
        return res;
    }

    /** 修改扎货明细（仅未分配可改，整表替换） */
    @PutMapping("/{id}/bundles")
    @Transactional
    public Map<String, Object> updateBundles(@PathVariable String id, @RequestBody List<BundleItem> bundles) {
        Map<String, Object> res = new HashMap<>();
        CutSheetCore core = cutSheetCoreMapper.selectById(id);
        if (core == null) {
            res.put("code", 404);
            res.put("message", "裁单不存在");
            return res;
        }
        if (core.getState() != null && core.getState() != 0) {
            res.put("code", 400);
            res.put("message", "仅未分配的裁单可修改扎货");
            return res;
        }
        if (bundles == null) bundles = Collections.emptyList();
        cutSheetBundleMapper.delete(new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, id));
        int bundleNo = 1;
        for (BundleItem item : bundles) {
            if (item.getSize() == null || item.getPieces() == null || item.getPieces() <= 0) continue;
            CutSheetBundle b = new CutSheetBundle();
            b.setCutSheetId(id);
            b.setCustomerId(item.getCustomerId());
            b.setBundleNo(item.getBundleNo() != null ? item.getBundleNo() : bundleNo);
            // 手工编辑扎货：默认写入 originSize，targetSize 置空（未归位）
            b.setSize(item.getSize());
            b.setOriginSize(item.getOriginSize() != null ? item.getOriginSize() : item.getSize());
            b.setTargetSize(item.getTargetSize());
            b.setPieces(item.getPieces());
            b.setClothIndex(item.getClothIndex() != null ? item.getClothIndex() : 1);
            b.setIsSplit(false);
            cutSheetBundleMapper.insert(b);
            bundleNo++;
        }
        syncActualTotalsFromBundles(id);
        res.put("code", 200);
        res.put("message", "扎货修改成功");
        return res;
    }

    /**
     * 单客户裁单创建：只写主表和子表，不直接生成扎货。
     * create-and-generate 会在它后面继续调用 generateBundlesInternal。
     */
    private CutSheetCore createCutSheetInternal(CutSheetCreateRequest request) {
        validateCreateRequest(request);
        List<CutSheetCreateRequest.CustomerItem> customers = normalizeCustomers(request);
        LocalDateTime cutTime = LocalDateTime.now();
        // 床号规则：同一个自然月内唯一；用户未填时自动取当月最大床号 + 1。
        synchronized (bedNumberLock) {
            assignBedNumbersForMonth(customers, cutTime, null);
        }

        int requestedTotal = request.getSizes().stream()
                .mapToInt(s -> s.getRequestedQty() != null ? s.getRequestedQty() : 0)
                .sum();
        int actualTotal = request.getSizes().stream()
                .mapToInt(s -> s.getActualQty() != null ? s.getActualQty() : (s.getRequestedQty() != null ? s.getRequestedQty() : 0))
                .sum();

        CutSheetCore core = new CutSheetCore();
        core.setId(UUID.randomUUID().toString().replace("-", ""));
        core.setCustomer(buildCoreCustomerName(customers));
        core.setCutTime(cutTime);
        core.setVariantNumber(resolveVariantNumber(request, customers.get(0)));
        core.setClothNumber(request.getClothNumber().trim());
        core.setRequestedTotal(requestedTotal);
        core.setActualTotal(actualTotal);
        core.setState(0);

        core.setBedNumber(customers.get(0).getBedNumber());
        cutSheetCoreMapper.insert(core);

        insertCutSheetChildren(core.getId(), request, customers);
        return core;
    }

    /**
     * 多客户同床创建：
     * 1. 先用所有客户需求合并后的输入跑一次扎货算法；
     * 2. 算法输出中每条扎货已标记 customerOrder；
     * 3. 再按客户拆成多个 cut_sheet_core，让列表和详情仍然“各写各的”。
     */
    private List<CutSheetCore> createMultiCustomerCutSheetsAndGenerate(
            CutSheetCreateRequest request,
            List<CutSheetCreateRequest.CustomerItem> customers) {
        validateCreateRequest(request);
        LocalDateTime cutTime = LocalDateTime.now();
        synchronized (bedNumberLock) {
            assignBedNumbersForMonth(customers, cutTime, null);
        }

        BundleGenerateInput input = buildGenerateInputFromRequest(request, customers);
        input.setMergeSmallBundleThreshold(request.getMergeSmallThreshold());
        BundleGenerateOutput output = bundleGenerateService.generate(input);
        if (output.getBundles() == null) {
            output.setBundles(Collections.emptyList());
        }

        // output.bundles 里的 customerOrder 是算法切分出的归属顺序。
        // 这里按 customerOrder 分组，分别落到各客户自己的裁单里。
        Map<Integer, List<BundleGenerateOutput.BundleRow>> bundlesByCustomerOrder = output.getBundles().stream()
                .collect(Collectors.groupingBy(BundleGenerateOutput.BundleRow::getCustomerOrder, LinkedHashMap::new, Collectors.toList()));
        List<CutSheetCore> created = new ArrayList<>();
        for (int i = 0; i < customers.size(); i++) {
            CutSheetCreateRequest.CustomerItem customer = customers.get(i);
            CutSheetCore core = createSingleCoreForCustomer(request, customer, cutTime);
            insertSingleCustomerChildren(core.getId(), request, customer);
            List<BundleGenerateOutput.BundleRow> rows = bundlesByCustomerOrder.getOrDefault(i + 1, Collections.emptyList());
            insertBundlesForCore(core.getId(), rows, false);
            syncActualTotalsFromBundles(core.getId());
            CutSheetCore refreshed = cutSheetCoreMapper.selectById(core.getId());
            created.add(refreshed != null ? refreshed : core);
        }
        return created;
    }

    private CutSheetCore createSingleCoreForCustomer(CutSheetCreateRequest request,
                                                    CutSheetCreateRequest.CustomerItem customer,
                                                    LocalDateTime cutTime) {
        CutSheetCore core = new CutSheetCore();
        core.setId(UUID.randomUUID().toString().replace("-", ""));
        core.setCustomer(customer.getCustomerName().trim());
        core.setCutTime(cutTime);
        core.setVariantNumber(resolveVariantNumber(request, customer));
        core.setClothNumber(request.getClothNumber().trim());
        core.setBedNumber(customer.getBedNumber());
        core.setRequestedTotal(sumDemandQty(customer.getDemands()));
        core.setActualTotal(0);
        core.setState(0);
        cutSheetCoreMapper.insert(core);
        return core;
    }

    private void validateCreateRequest(CutSheetCreateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("裁单信息不能为空");
        }
        boolean hasCustomers = request.getCustomers() != null && !request.getCustomers().isEmpty();
        if (!hasCustomers && (request.getCustomer() == null || request.getCustomer().isBlank())) {
            throw new IllegalArgumentException("客户名不能为空");
        }
        if (!hasCustomers && (request.getVariantNumber() == null || request.getVariantNumber().isBlank())) {
            throw new IllegalArgumentException("款号不能为空");
        }
        if (request.getClothNumber() == null || request.getClothNumber().isBlank()) {
            throw new IllegalArgumentException("布号不能为空");
        }
        if (!hasCustomers && (request.getDemands() == null || request.getDemands().isEmpty())) {
            throw new IllegalArgumentException("用户需求（每个尺码件数或比例）不能为空");
        }
        if (hasCustomers) {
            for (int i = 0; i < request.getCustomers().size(); i++) {
                CutSheetCreateRequest.CustomerItem customer = request.getCustomers().get(i);
                if (customer == null || customer.getCustomerName() == null || customer.getCustomerName().isBlank()) {
                    throw new IllegalArgumentException("第 " + (i + 1) + " 个客户名不能为空");
                }
                if (customer.getVariantNumber() == null || customer.getVariantNumber().isBlank()) {
                    throw new IllegalArgumentException("第 " + (i + 1) + " 个客户款号不能为空");
                }
                if (customer.getBedNumber() != null && customer.getBedNumber() <= 0) {
                    throw new IllegalArgumentException("第 " + (i + 1) + " 个客户床号必须大于0");
                }
                if (customer.getDemands() == null || customer.getDemands().isEmpty()) {
                    throw new IllegalArgumentException("第 " + (i + 1) + " 个客户需求不能为空");
                }
            }
        }
        if (request.getSizes() == null || request.getSizes().isEmpty()) {
            throw new IllegalArgumentException("图纸上每尺码件数不能为空");
        }
        if (request.getCloths() == null || request.getCloths().isEmpty()) {
            throw new IllegalArgumentException("每条布生产件数不能为空");
        }
    }

    /**
     * 写入裁单子表。
     * cut_sheet_demand 保存“整床汇总需求”，customer/customer_demand 保存多客户明细，
     * size 保存图纸尺码件数，cloth 保存每条布的层数/生产件数。
     */
    private void insertCutSheetChildren(String cutSheetId, CutSheetCreateRequest request,
                                        List<CutSheetCreateRequest.CustomerItem> resolvedCustomers) {
        // 注意：resolvedCustomers 是已经分配过床号的客户列表。
        // 不能在这里重新 normalizeCustomers(request)，否则用户未填写床号时会重新读到 null，
        // 导致 cut_sheet_customer.bed_number 插入失败。
        List<CutSheetCreateRequest.CustomerItem> customers = resolvedCustomers != null
                ? resolvedCustomers
                : normalizeCustomers(request);
        List<CutSheetCreateRequest.DemandItem> aggregateDemands = aggregateCustomerDemands(customers);

        for (CutSheetCreateRequest.DemandItem item : aggregateDemands) {
            if (item.getSize() == null) continue;
            boolean hasQty = item.getDemandQty() != null && item.getDemandQty().compareTo(BigDecimal.ZERO) > 0;
            boolean hasRatio = item.getDemandRatio() != null && item.getDemandRatio().compareTo(BigDecimal.ZERO) > 0;
            if (!hasQty && !hasRatio) continue;
            CutSheetDemand demand = new CutSheetDemand();
            demand.setCutSheetId(cutSheetId);
            demand.setSize(item.getSize());
            demand.setDemandQty(hasQty ? item.getDemandQty() : null);
            demand.setDemandRatio(hasRatio ? item.getDemandRatio() : null);
            cutSheetDemandMapper.insert(demand);
        }

        int customerOrder = 1;
        for (CutSheetCreateRequest.CustomerItem item : customers) {
            CutSheetCustomer customer = new CutSheetCustomer();
            customer.setCutSheetId(cutSheetId);
            customer.setCustomerName(item.getCustomerName().trim());
            customer.setBedNumber(item.getBedNumber());
            customer.setCustomerOrder(customerOrder++);
            customer.setRequestedTotal(sumDemandQty(item.getDemands()));
            customer.setActualTotal(0);
            cutSheetCustomerMapper.insert(customer);

            for (CutSheetCreateRequest.DemandItem demandItem : item.getDemands()) {
                if (demandItem.getSize() == null) continue;
                boolean hasQty = demandItem.getDemandQty() != null && demandItem.getDemandQty().compareTo(BigDecimal.ZERO) > 0;
                boolean hasRatio = demandItem.getDemandRatio() != null && demandItem.getDemandRatio().compareTo(BigDecimal.ZERO) > 0;
                if (!hasQty && !hasRatio) continue;
                CutSheetCustomerDemand demand = new CutSheetCustomerDemand();
                demand.setCutSheetId(cutSheetId);
                demand.setCutSheetCustomerId(customer.getId());
                demand.setSize(demandItem.getSize());
                demand.setDemandQty(hasQty ? demandItem.getDemandQty() : null);
                demand.setDemandRatio(hasRatio ? demandItem.getDemandRatio() : null);
                cutSheetCustomerDemandMapper.insert(demand);
            }
        }

        for (CutSheetCreateRequest.SizeItem item : request.getSizes()) {
            CutSheetSize size = new CutSheetSize();
            size.setCutSheetId(cutSheetId);
            size.setSize(item.getSize() != null ? item.getSize() : 0);
            int reqQty = item.getRequestedQty() != null ? item.getRequestedQty() : 0;
            size.setRequestedQty(reqQty);
            size.setActualQty(item.getActualQty() != null ? item.getActualQty() : reqQty);
            cutSheetSizeMapper.insert(size);
        }

        for (CutSheetCreateRequest.ClothItem item : request.getCloths()) {
            CutSheetCloth cloth = new CutSheetCloth();
            cloth.setCutSheetId(cutSheetId);
            cloth.setClothIndex(item.getClothIndex() != null ? item.getClothIndex() : 0);
            cloth.setPlannedPieces(item.getPlannedPieces() != null ? item.getPlannedPieces() : 0);
            cutSheetClothMapper.insert(cloth);
        }
    }

    private void insertSingleCustomerChildren(String cutSheetId,
                                              CutSheetCreateRequest request,
                                              CutSheetCreateRequest.CustomerItem customer) {
        for (CutSheetCreateRequest.DemandItem item : customer.getDemands()) {
            if (item.getSize() == null) continue;
            boolean hasQty = item.getDemandQty() != null && item.getDemandQty().compareTo(BigDecimal.ZERO) > 0;
            boolean hasRatio = item.getDemandRatio() != null && item.getDemandRatio().compareTo(BigDecimal.ZERO) > 0;
            if (!hasQty && !hasRatio) continue;
            CutSheetDemand demand = new CutSheetDemand();
            demand.setCutSheetId(cutSheetId);
            demand.setSize(item.getSize());
            demand.setDemandQty(hasQty ? item.getDemandQty() : null);
            demand.setDemandRatio(hasRatio ? item.getDemandRatio() : null);
            cutSheetDemandMapper.insert(demand);
        }

        for (CutSheetCreateRequest.SizeItem item : request.getSizes()) {
            CutSheetSize size = new CutSheetSize();
            size.setCutSheetId(cutSheetId);
            size.setSize(item.getSize() != null ? item.getSize() : 0);
            int reqQty = item.getRequestedQty() != null ? item.getRequestedQty() : 0;
            size.setRequestedQty(reqQty);
            size.setActualQty(item.getActualQty() != null ? item.getActualQty() : reqQty);
            cutSheetSizeMapper.insert(size);
        }

        for (CutSheetCreateRequest.ClothItem item : request.getCloths()) {
            CutSheetCloth cloth = new CutSheetCloth();
            cloth.setCutSheetId(cutSheetId);
            cloth.setClothIndex(item.getClothIndex() != null ? item.getClothIndex() : 0);
            cloth.setPlannedPieces(item.getPlannedPieces() != null ? item.getPlannedPieces() : 0);
            cutSheetClothMapper.insert(cloth);
        }
    }

    private CutSheetSimpleResponse buildCreateResponse(CutSheetCore core, CutSheetCreateRequest request) {
        CutSheetSimpleResponse data = new CutSheetSimpleResponse();
        data.setId(core.getId());
        data.setCustomer(core.getCustomer());
        data.setVariantNumber(core.getVariantNumber());
        data.setBedNumber(core.getBedNumber());
        data.setClothNumber(core.getClothNumber());
        data.setRequestedTotal(core.getRequestedTotal());
        data.setActualTotal(core.getActualTotal());
        List<CutSheetCreateRequest.CustomerItem> customers = normalizeCustomers(request);
        data.setCustomers(customers);
        data.setDemands(aggregateCustomerDemands(customers));
        data.setSizes(request.getSizes());
        data.setCloths(request.getCloths());
        return data;
    }

    /**
     * 统一单客户和多客户输入格式。
     * 早期接口只有 customer/variantNumber/demands，后面扩展了 customers；
     * 通过这个方法把两种输入都转成 customers 列表，减少后续逻辑分支。
     */
    private List<CutSheetCreateRequest.CustomerItem> normalizeCustomers(CutSheetCreateRequest request) {
        if (request.getCustomers() != null && !request.getCustomers().isEmpty()) {
            return request.getCustomers().stream()
                    .filter(Objects::nonNull)
                    .map(item -> {
                        CutSheetCreateRequest.CustomerItem out = new CutSheetCreateRequest.CustomerItem();
                        out.setCustomerName(item.getCustomerName() != null ? item.getCustomerName().trim() : "");
                        out.setVariantNumber(item.getVariantNumber() != null ? item.getVariantNumber().trim() : "");
                        out.setBedNumber(item.getBedNumber());
                        out.setDemands(item.getDemands() != null ? item.getDemands() : Collections.emptyList());
                        return out;
                    })
                    .collect(Collectors.toList());
        }

        CutSheetCreateRequest.CustomerItem single = new CutSheetCreateRequest.CustomerItem();
        single.setCustomerName(request.getCustomer() != null ? request.getCustomer().trim() : "");
        single.setVariantNumber(request.getVariantNumber() != null ? request.getVariantNumber().trim() : "");
        single.setBedNumber(request.getBedNumber());
        single.setDemands(request.getDemands() != null ? request.getDemands() : Collections.emptyList());
        return new ArrayList<>(Collections.singletonList(single));
    }

    private String resolveVariantNumber(CutSheetCreateRequest request, CutSheetCreateRequest.CustomerItem customer) {
        if (customer != null && customer.getVariantNumber() != null && !customer.getVariantNumber().isBlank()) {
            return customer.getVariantNumber().trim();
        }
        return request.getVariantNumber() != null ? request.getVariantNumber().trim() : "";
    }

    private String buildCoreCustomerName(List<CutSheetCreateRequest.CustomerItem> customers) {
        if (customers == null || customers.isEmpty()) {
            return "";
        }
        if (customers.size() == 1) {
            return customers.get(0).getCustomerName();
        }
        return customers.stream()
                .map(CutSheetCreateRequest.CustomerItem::getCustomerName)
                .filter(Objects::nonNull)
                .filter(name -> !name.isBlank())
                .collect(Collectors.joining("+"));
    }

    /**
     * 汇总多客户需求。
     * 裁单算法先看整床总需求，所以这里把同尺码需求件数/比例加总。
     */
    private List<CutSheetCreateRequest.DemandItem> aggregateCustomerDemands(List<CutSheetCreateRequest.CustomerItem> customers) {
        Map<Integer, CutSheetCreateRequest.DemandItem> map = new LinkedHashMap<>();
        if (customers == null) {
            return Collections.emptyList();
        }
        for (CutSheetCreateRequest.CustomerItem customer : customers) {
            if (customer.getDemands() == null) continue;
            for (CutSheetCreateRequest.DemandItem item : customer.getDemands()) {
                if (item == null || item.getSize() == null) continue;
                CutSheetCreateRequest.DemandItem sum = map.computeIfAbsent(item.getSize(), size -> {
                    CutSheetCreateRequest.DemandItem created = new CutSheetCreateRequest.DemandItem();
                    created.setSize(size);
                    created.setDemandQty(BigDecimal.ZERO);
                    created.setDemandRatio(BigDecimal.ZERO);
                    return created;
                });
                if (item.getDemandQty() != null && item.getDemandQty().compareTo(BigDecimal.ZERO) > 0) {
                    sum.setDemandQty(sum.getDemandQty().add(item.getDemandQty()));
                }
                if (item.getDemandRatio() != null && item.getDemandRatio().compareTo(BigDecimal.ZERO) > 0) {
                    sum.setDemandRatio(sum.getDemandRatio().add(item.getDemandRatio()));
                }
            }
        }
        return map.values().stream()
                .sorted(Comparator.comparingInt(CutSheetCreateRequest.DemandItem::getSize))
                .collect(Collectors.toList());
    }

    private int sumDemandQty(List<CutSheetCreateRequest.DemandItem> demands) {
        if (demands == null) return 0;
        BigDecimal total = BigDecimal.ZERO;
        for (CutSheetCreateRequest.DemandItem item : demands) {
            if (item != null && item.getDemandQty() != null && item.getDemandQty().compareTo(BigDecimal.ZERO) > 0) {
                total = total.add(item.getDemandQty());
            }
        }
        return total.setScale(0, java.math.RoundingMode.HALF_UP).intValue();
    }

    /**
     * 为本次请求内的客户分配床号。
     * - 用户手填床号：校验本次请求内不重复、当月数据库中不重复；
     * - 用户不填床号：从当月最大床号开始递增分配。
     */
    private void assignBedNumbersForMonth(List<CutSheetCreateRequest.CustomerItem> customers,
                                          LocalDateTime cutTime,
                                          String excludeId) {
        Set<Integer> usedInRequest = new HashSet<>();
        for (CutSheetCreateRequest.CustomerItem customer : customers) {
            Integer bedNumber = customer.getBedNumber();
            if (bedNumber == null || bedNumber <= 0) {
                continue;
            }
            if (!usedInRequest.add(bedNumber)) {
                throw new IllegalArgumentException("本次录入中床号 " + bedNumber + " 重复，请换一个床号");
            }
            if (existsBedNumberInMonth(cutTime, bedNumber, excludeId)) {
                throw new IllegalArgumentException("本月床号 " + bedNumber + " 已存在，请换一个床号");
            }
        }

        int next = computeNextBedNumberForMonth(cutTime);
        for (CutSheetCreateRequest.CustomerItem customer : customers) {
            if (customer.getBedNumber() != null && customer.getBedNumber() > 0) {
                continue;
            }
            while (usedInRequest.contains(next) || existsBedNumberInMonth(cutTime, next, excludeId)) {
                next++;
            }
            customer.setBedNumber(next);
            usedInRequest.add(next);
            next++;
        }
    }

    /**
     * 多客户创建时，数据库里还没有 customerId。
     * 因此临时用 customerOrder 作为算法切分依据，真正落库时再换成各裁单自己的数据。
     */
    private BundleGenerateInput buildGenerateInputFromRequest(CutSheetCreateRequest request,
                                                              List<CutSheetCreateRequest.CustomerItem> customers) {
        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(request.getSizes().stream().map(s -> {
            BundleGenerateInput.SizeQty q = new BundleGenerateInput.SizeQty();
            q.setSize(s.getSize() != null ? s.getSize() : 0);
            q.setRequestedQty(s.getRequestedQty() != null ? s.getRequestedQty() : 0);
            return q;
        }).sorted(Comparator.comparingInt(BundleGenerateInput.SizeQty::getSize)).collect(Collectors.toList()));
        input.setCloths(request.getCloths().stream().map(c -> {
            BundleGenerateInput.ClothPieces p = new BundleGenerateInput.ClothPieces();
            p.setClothIndex(c.getClothIndex() != null ? c.getClothIndex() : 0);
            p.setPlannedPieces(c.getPlannedPieces() != null ? c.getPlannedPieces() : 0);
            return p;
        }).collect(Collectors.toList()));
        List<BundleGenerateInput.CustomerDemand> generateCustomers = new ArrayList<>();
        for (int i = 0; i < customers.size(); i++) {
            CutSheetCreateRequest.CustomerItem customer = customers.get(i);
            BundleGenerateInput.CustomerDemand item = new BundleGenerateInput.CustomerDemand();
            item.setCustomerId((long) (i + 1));
            item.setCustomerName(customer.getCustomerName());
            item.setBedNumber(customer.getBedNumber());
            item.setCustomerOrder(i + 1);
            item.setDemands(customer.getDemands().stream().map(d -> {
                BundleGenerateInput.CustomerSizeDemand demand = new BundleGenerateInput.CustomerSizeDemand();
                demand.setSize(d.getSize() != null ? d.getSize() : 0);
                demand.setDemandQty(d.getDemandQty());
                demand.setDemandRatio(d.getDemandRatio());
                return demand;
            }).collect(Collectors.toList()));
            generateCustomers.add(item);
        }
        input.setCustomers(generateCustomers);
        return input;
    }

    private void insertBundlesForCore(String cutSheetId, List<BundleGenerateOutput.BundleRow> rows, boolean keepCustomerId) {
        cutSheetBundleMapper.delete(new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, cutSheetId));
        for (BundleGenerateOutput.BundleRow row : rows) {
            CutSheetBundle b = new CutSheetBundle();
            b.setCutSheetId(cutSheetId);
            b.setCustomerId(keepCustomerId ? row.getCustomerId() : null);
            b.setBundleNo(row.getBundleNo());
            int originSize = row.getOriginSize();
            b.setSize(originSize);
            b.setOriginSize(originSize);
            b.setTargetSize(row.getTargetSize() > 0 ? row.getTargetSize() : null);
            b.setPieces(row.getPieces());
            b.setClothIndex(row.getClothIndex());
            b.setIsSplit(row.isSplit());
            cutSheetBundleMapper.insert(b);
        }
    }

    private List<CutSheetCreateRequest.CustomerItem> loadCustomerItems(String cutSheetId) {
        List<CutSheetCustomer> customers = cutSheetCustomerMapper.selectList(
                new LambdaQueryWrapper<CutSheetCustomer>()
                        .eq(CutSheetCustomer::getCutSheetId, cutSheetId)
                        .orderByAsc(CutSheetCustomer::getCustomerOrder));
        if (customers.isEmpty()) {
            return Collections.emptyList();
        }
        List<CutSheetCustomerDemand> demands = cutSheetCustomerDemandMapper.selectList(
                new LambdaQueryWrapper<CutSheetCustomerDemand>()
                        .eq(CutSheetCustomerDemand::getCutSheetId, cutSheetId)
                        .orderByAsc(CutSheetCustomerDemand::getSize));
        Map<Long, List<CutSheetCustomerDemand>> demandMap = demands.stream()
                .collect(Collectors.groupingBy(CutSheetCustomerDemand::getCutSheetCustomerId, LinkedHashMap::new, Collectors.toList()));
        List<CutSheetCreateRequest.CustomerItem> result = new ArrayList<>();
        for (CutSheetCustomer customer : customers) {
            CutSheetCreateRequest.CustomerItem item = new CutSheetCreateRequest.CustomerItem();
            item.setCustomerName(customer.getCustomerName());
            item.setBedNumber(customer.getBedNumber());
            List<CutSheetCreateRequest.DemandItem> customerDemands = demandMap
                    .getOrDefault(customer.getId(), Collections.emptyList())
                    .stream()
                    .map(d -> {
                        CutSheetCreateRequest.DemandItem demand = new CutSheetCreateRequest.DemandItem();
                        demand.setSize(d.getSize());
                        demand.setDemandQty(d.getDemandQty());
                        demand.setDemandRatio(d.getDemandRatio());
                        return demand;
                    })
                    .collect(Collectors.toList());
            item.setDemands(customerDemands);
            result.add(item);
        }
        return result;
    }

    private Integer extractMergeThreshold(Map<String, Object> body) {
        if (body == null || !body.containsKey("mergeSmallThreshold")) {
            return null;
        }
        Object v = body.get("mergeSmallThreshold");
        if (v == null) {
            return null;
        }
        try {
            return v instanceof Number ? ((Number) v).intValue() : Integer.parseInt(v.toString());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /**
     * 从数据库读取裁单输入，调用核心算法生成扎货，并把结果落回 cut_sheet_bundle。
     * 这个方法同时回写 actualTotal、各尺码 actualQty、客户 actualTotal，
     * 保证裁单详情页显示和扎货明细保持一致。
     */
    private BundleGenerateOutput generateBundlesInternal(String id, Integer mergeSmallThreshold) {
        CutSheetCore core = cutSheetCoreMapper.selectById(id);
        if (core == null) {
            throw new IllegalArgumentException("裁单不存在");
        }
        List<CutSheetSize> sizes = cutSheetSizeMapper.selectList(
                new LambdaQueryWrapper<CutSheetSize>().eq(CutSheetSize::getCutSheetId, id).orderByAsc(CutSheetSize::getSize));
        List<CutSheetDemand> demands = cutSheetDemandMapper.selectList(
                new LambdaQueryWrapper<CutSheetDemand>().eq(CutSheetDemand::getCutSheetId, id));
        List<CutSheetCustomer> customers = cutSheetCustomerMapper.selectList(
                new LambdaQueryWrapper<CutSheetCustomer>().eq(CutSheetCustomer::getCutSheetId, id).orderByAsc(CutSheetCustomer::getCustomerOrder));
        List<CutSheetCustomerDemand> customerDemands = cutSheetCustomerDemandMapper.selectList(
                new LambdaQueryWrapper<CutSheetCustomerDemand>().eq(CutSheetCustomerDemand::getCutSheetId, id));
        List<CutSheetCloth> cloths = cutSheetClothMapper.selectList(
                new LambdaQueryWrapper<CutSheetCloth>().eq(CutSheetCloth::getCutSheetId, id).orderByAsc(CutSheetCloth::getClothIndex));

        BundleGenerateInput input = buildGenerateInput(sizes, demands, cloths, customers, customerDemands);
        input.setMergeSmallBundleThreshold(mergeSmallThreshold);

        BundleGenerateOutput output = bundleGenerateService.generate(input);
        if (output.getBundles() == null) {
            output.setBundles(Collections.emptyList());
        }

        // 重新生成时采用整表替换：先删旧扎货，再插入算法输出，避免旧数据残留。
        cutSheetBundleMapper.delete(new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, id));
        for (BundleGenerateOutput.BundleRow row : output.getBundles()) {
            CutSheetBundle b = new CutSheetBundle();
            b.setCutSheetId(id);
            b.setCustomerId(row.getCustomerId());
            b.setBundleNo(row.getBundleNo());
            int originSize = row.getOriginSize();
            b.setSize(originSize);
            b.setOriginSize(originSize);
            b.setTargetSize(row.getTargetSize() > 0 ? row.getTargetSize() : null);
            b.setPieces(row.getPieces());
            b.setClothIndex(row.getClothIndex());
            b.setIsSplit(row.isSplit());
            cutSheetBundleMapper.insert(b);
        }

        core.setActualTotal(output.getActualTotal());
        cutSheetCoreMapper.updateById(core);
        updateActualQtyBySize(id, sizes, output.getActualQtyBySize());
        updateActualQtyByCustomer(id);
        return output;
    }

    private BundleGenerateInput buildGenerateInput(List<CutSheetSize> sizes, List<CutSheetDemand> demands, List<CutSheetCloth> cloths,
                                                   List<CutSheetCustomer> customers, List<CutSheetCustomerDemand> customerDemands) {
        BundleGenerateInput input = new BundleGenerateInput();
        Map<Integer, BundleGenerateInput.SizeQty> sizeMap = new HashMap<>();

        for (CutSheetSize s : sizes) {
            int size = s.getSize() != null ? s.getSize() : 0;
            BundleGenerateInput.SizeQty q = new BundleGenerateInput.SizeQty();
            q.setSize(size);
            q.setRequestedQty(s.getRequestedQty() != null ? s.getRequestedQty() : 0);
            sizeMap.put(size, q);
        }

        if (demands != null) {
            for (CutSheetDemand d : demands) {
                if (d.getSize() == null) {
                    continue;
                }
                int size = d.getSize();
                BundleGenerateInput.SizeQty q = sizeMap.get(size);
                if (q == null) {
                    q = new BundleGenerateInput.SizeQty();
                    q.setSize(size);
                    q.setRequestedQty(0);
                    sizeMap.put(size, q);
                }
                q.setDemandQty(d.getDemandQty());
                q.setDemandRatio(d.getDemandRatio());
            }
        }

        input.setSizes(sizeMap.values().stream()
                .sorted(Comparator.comparingInt(BundleGenerateInput.SizeQty::getSize))
                .collect(Collectors.toList()));
        input.setCloths(cloths.stream().map(c -> {
            BundleGenerateInput.ClothPieces p = new BundleGenerateInput.ClothPieces();
            p.setClothIndex(c.getClothIndex() != null ? c.getClothIndex() : 0);
            p.setPlannedPieces(c.getPlannedPieces() != null ? c.getPlannedPieces() : 0);
            return p;
        }).collect(Collectors.toList()));
        input.setCustomers(buildGenerateCustomers(customers, customerDemands));
        return input;
    }

    private List<BundleGenerateInput.CustomerDemand> buildGenerateCustomers(List<CutSheetCustomer> customers,
                                                                            List<CutSheetCustomerDemand> customerDemands) {
        if (customers == null || customers.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, List<CutSheetCustomerDemand>> demandMap = customerDemands == null ? Collections.emptyMap()
                : customerDemands.stream().collect(Collectors.groupingBy(CutSheetCustomerDemand::getCutSheetCustomerId));
        List<BundleGenerateInput.CustomerDemand> result = new ArrayList<>();
        for (CutSheetCustomer customer : customers) {
            BundleGenerateInput.CustomerDemand item = new BundleGenerateInput.CustomerDemand();
            item.setCustomerId(customer.getId());
            item.setCustomerName(customer.getCustomerName());
            item.setBedNumber(customer.getBedNumber());
            item.setCustomerOrder(customer.getCustomerOrder() != null ? customer.getCustomerOrder() : result.size() + 1);
            item.setDemands(demandMap.getOrDefault(customer.getId(), Collections.emptyList()).stream()
                    .map(d -> {
                        BundleGenerateInput.CustomerSizeDemand demand = new BundleGenerateInput.CustomerSizeDemand();
                        demand.setSize(d.getSize() != null ? d.getSize() : 0);
                        demand.setDemandQty(d.getDemandQty());
                        demand.setDemandRatio(d.getDemandRatio());
                        return demand;
                    })
                    .collect(Collectors.toList()));
            result.add(item);
        }
        return result;
    }

    private void updateActualQtyBySize(String cutSheetId, List<CutSheetSize> sizes, List<BundleGenerateOutput.SizeQty> actualQtyBySize) {
        if (actualQtyBySize == null || actualQtyBySize.isEmpty()) {
            return;
        }
        for (BundleGenerateOutput.SizeQty sq : actualQtyBySize) {
            CutSheetSize sz = sizes.stream()
                    .filter(s -> s.getSize() != null && s.getSize() == sq.getSize())
                    .findFirst()
                    .orElse(null);
            if (sz != null) {
                sz.setActualQty(sq.getActualQty());
                cutSheetSizeMapper.updateById(sz);
            }
        }
    }

    private void syncActualTotalsFromBundles(String cutSheetId) {
        List<CutSheetBundle> stored = cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, cutSheetId));
        Map<Integer, Integer> actualBySize = new HashMap<>();
        int actualTotal = 0;
        for (CutSheetBundle b : stored) {
            int pieces = b.getPieces() != null ? b.getPieces() : 0;
            if (pieces <= 0) continue;
            int effectiveSize = (b.getTargetSize() != null && b.getTargetSize() > 0)
                    ? b.getTargetSize()
                    : (b.getOriginSize() != null ? b.getOriginSize() : (b.getSize() != null ? b.getSize() : 0));
            actualBySize.merge(effectiveSize, pieces, Integer::sum);
            actualTotal += pieces;
        }

        CutSheetCore core = cutSheetCoreMapper.selectById(cutSheetId);
        if (core != null) {
            core.setActualTotal(actualTotal);
            cutSheetCoreMapper.updateById(core);
        }

        List<CutSheetSize> sizes = cutSheetSizeMapper.selectList(
                new LambdaQueryWrapper<CutSheetSize>().eq(CutSheetSize::getCutSheetId, cutSheetId));
        for (CutSheetSize size : sizes) {
            if (size.getSize() != null) {
                size.setActualQty(actualBySize.getOrDefault(size.getSize(), 0));
                cutSheetSizeMapper.updateById(size);
            }
        }
        updateActualQtyByCustomer(cutSheetId);
    }

    private void updateActualQtyByCustomer(String cutSheetId) {
        List<CutSheetCustomer> customers = cutSheetCustomerMapper.selectList(
                new LambdaQueryWrapper<CutSheetCustomer>().eq(CutSheetCustomer::getCutSheetId, cutSheetId));
        if (customers.isEmpty()) {
            return;
        }
        Map<Long, Integer> totals = new HashMap<>();
        for (CutSheetBundle b : cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, cutSheetId))) {
            if (b.getCustomerId() == null) continue;
            int pieces = b.getPieces() != null ? b.getPieces() : 0;
            if (pieces > 0) {
                totals.merge(b.getCustomerId(), pieces, Integer::sum);
            }
        }
        for (CutSheetCustomer customer : customers) {
            customer.setActualTotal(totals.getOrDefault(customer.getId(), 0));
            cutSheetCustomerMapper.updateById(customer);
        }
    }

    /** 本月下一个床号（每月归零） */
    private int computeNextBedNumberForCurrentMonth() {
        return computeNextBedNumber(null);
    }

    private int computeNextBedNumberForMonth(LocalDateTime cutTime) {
        LocalDateTime start = cutTime.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime end = start.plusMonths(1);
        LambdaQueryWrapper<CutSheetCore> q = new LambdaQueryWrapper<>();
        q.ge(CutSheetCore::getCutTime, start).lt(CutSheetCore::getCutTime, end);
        List<CutSheetCore> list = cutSheetCoreMapper.selectList(q);
        int max = list.stream()
                .mapToInt(c -> c.getBedNumber() != null ? c.getBedNumber() : 0)
                .max()
                .orElse(0);
        return max + 1;
    }

    private boolean existsBedNumberInMonth(LocalDateTime cutTime, int bedNumber, String excludeId) {
        LocalDateTime start = cutTime.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime end = start.plusMonths(1);
        LambdaQueryWrapper<CutSheetCore> q = new LambdaQueryWrapper<>();
        q.ge(CutSheetCore::getCutTime, start)
                .lt(CutSheetCore::getCutTime, end)
                .eq(CutSheetCore::getBedNumber, bedNumber);
        if (excludeId != null && !excludeId.isBlank()) {
            q.ne(CutSheetCore::getId, excludeId);
        }
        return cutSheetCoreMapper.selectCount(q) > 0;
    }

    /** 指定月份(yyyy-MM)下一个床号，空则用本月 */
    private int computeNextBedNumber(String monthStr) {
        LocalDateTime start;
        if (monthStr != null && !monthStr.isBlank()) {
            try {
                DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM");
                LocalDate d = LocalDate.parse(monthStr.trim(), fmt);
                start = d.atStartOfDay();
            } catch (Exception e) {
                start = LocalDateTime.now().withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
            }
        } else {
            LocalDateTime now = LocalDateTime.now();
            start = now.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);
        }
        LocalDateTime end = start.plusMonths(1);
        LambdaQueryWrapper<CutSheetCore> q = new LambdaQueryWrapper<>();
        q.ge(CutSheetCore::getCutTime, start).lt(CutSheetCore::getCutTime, end);
        List<CutSheetCore> list = cutSheetCoreMapper.selectList(q);
        int max = list.stream()
                .mapToInt(c -> c.getBedNumber() != null ? c.getBedNumber() : 0)
                .max()
                .orElse(0);
        return max + 1;
    }

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private LocalDateTime parseDateToStartOfDay(String dateStr) {
        try {
            LocalDate d = LocalDate.parse(dateStr.trim(), DATE_FMT);
            return d.atStartOfDay();
        } catch (Exception e) {
            return null;
        }
    }

    private LocalDateTime parseDateToEndOfDay(String dateStr) {
        try {
            LocalDate d = LocalDate.parse(dateStr.trim(), DATE_FMT);
            return d.atTime(23, 59, 59, 999_000_000);
        } catch (Exception e) {
            return null;
        }
    }

    /** 级联删除裁单（子表后删主表） */
    private void deleteCutSheetCascade(String cutSheetId) {
        cutSheetBundleMapper.delete(new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, cutSheetId));
        cutSheetClothMapper.delete(new LambdaQueryWrapper<CutSheetCloth>().eq(CutSheetCloth::getCutSheetId, cutSheetId));
        cutSheetSizeMapper.delete(new LambdaQueryWrapper<CutSheetSize>().eq(CutSheetSize::getCutSheetId, cutSheetId));
        cutSheetDemandMapper.delete(new LambdaQueryWrapper<CutSheetDemand>().eq(CutSheetDemand::getCutSheetId, cutSheetId));
        cutSheetCoreMapper.deleteById(cutSheetId);
    }
}
