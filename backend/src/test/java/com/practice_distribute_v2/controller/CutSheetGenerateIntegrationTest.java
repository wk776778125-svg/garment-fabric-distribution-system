package com.practice_distribute_v2.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.practice_distribute_v2.domain.*;
import com.practice_distribute_v2.dto.BundleGenerateInput;
import com.practice_distribute_v2.dto.BundleGenerateOutput;
import com.practice_distribute_v2.mapper.*;
import com.practice_distribute_v2.service.BundleGenerateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import com.jayway.jsonpath.JsonPath;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 集成测试：模拟 Controller 从 DB 读取数据 → generate → 验证扎货与各尺码实际件数。
 * 用户场景：预期 S:76 M:135 L:45 XL:44，总 300 件。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CutSheetGenerateIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CutSheetCoreMapper cutSheetCoreMapper;
    @Autowired
    private CutSheetSizeMapper cutSheetSizeMapper;
    @Autowired
    private CutSheetDemandMapper cutSheetDemandMapper;
    @Autowired
    private CutSheetClothMapper cutSheetClothMapper;
    @Autowired
    private CutSheetBundleMapper cutSheetBundleMapper;
    @Autowired
    private BundleGenerateService bundleGenerateService;

    private String cutSheetId;

    @BeforeEach
    void setUp() {
        cutSheetId = UUID.randomUUID().toString().replace("-", "");
        // 清理可能存在的旧数据
        cutSheetBundleMapper.delete(new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, cutSheetId));
        cutSheetClothMapper.delete(new LambdaQueryWrapper<CutSheetCloth>().eq(CutSheetCloth::getCutSheetId, cutSheetId));
        cutSheetDemandMapper.delete(new LambdaQueryWrapper<CutSheetDemand>().eq(CutSheetDemand::getCutSheetId, cutSheetId));
        cutSheetSizeMapper.delete(new LambdaQueryWrapper<CutSheetSize>().eq(CutSheetSize::getCutSheetId, cutSheetId));
        cutSheetCoreMapper.deleteById(cutSheetId);
    }

    /**
     * 插入用户场景数据：图纸 S-1 M-2 L-1 XL-1，4布 15+16+14+15=60层，需求 S:76 M:135 L:45 XL:44
     */
    private void insertUserScenarioData() {
        CutSheetCore core = new CutSheetCore();
        core.setId(cutSheetId);
        core.setCustomer("测试客户");
        core.setCutTime(LocalDateTime.now());
        core.setVariantNumber("TEST001");
        core.setBedNumber(1);
        core.setClothNumber("布A");
        core.setRequestedTotal(5);  // 图纸单层 1+2+1+1
        core.setActualTotal(0);
        core.setState(0);
        cutSheetCoreMapper.insert(core);

        // 图纸尺码：requestedQty = 图纸单层件数（pattern）
        for (int[] s : new int[][]{{1, 1}, {2, 2}, {3, 1}, {4, 1}}) {
            CutSheetSize size = new CutSheetSize();
            size.setCutSheetId(cutSheetId);
            size.setSize(s[0]);
            size.setRequestedQty(s[1]);
            size.setActualQty(0);
            cutSheetSizeMapper.insert(size);
        }

        // 客户需求：demandQty = 各尺码目标件数
        for (int[] d : new int[][]{{1, 76}, {2, 135}, {3, 45}, {4, 44}}) {
            CutSheetDemand demand = new CutSheetDemand();
            demand.setCutSheetId(cutSheetId);
            demand.setSize(d[0]);
            demand.setDemandQty(BigDecimal.valueOf(d[1]));
            demand.setDemandRatio(null);
            cutSheetDemandMapper.insert(demand);
        }

        // 每条布件数
        for (int[] c : new int[][]{{1, 15}, {2, 16}, {3, 14}, {4, 15}}) {
            CutSheetCloth cloth = new CutSheetCloth();
            cloth.setCutSheetId(cutSheetId);
            cloth.setClothIndex(c[0]);
            cloth.setPlannedPieces(c[1]);
            cutSheetClothMapper.insert(cloth);
        }
    }

    @Test
    void generate_userScenario_expectS76M135L45XL44() throws Exception {
        insertUserScenarioData();

        mockMvc.perform(post("/api/cut-sheets/{id}/generate", cutSheetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // 从 DB 读取扎货，按有效尺码汇总
        List<CutSheetBundle> bundles = cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, cutSheetId));

        Map<Integer, Integer> actualBySize = new HashMap<>();
        int total = 0;
        for (CutSheetBundle b : bundles) {
            int eff = (b.getTargetSize() != null && b.getTargetSize() > 0) ? b.getTargetSize() : (b.getOriginSize() != null ? b.getOriginSize() : b.getSize());
            int pieces = b.getPieces() != null ? b.getPieces() : 0;
            actualBySize.merge(eff, pieces, Integer::sum);
            total += pieces;
        }

        assertEquals(300, total, "总件数应为 300");
        assertEquals(76, actualBySize.getOrDefault(1, 0), "S 应为 76 件");
        assertEquals(135, actualBySize.getOrDefault(2, 0), "M 应为 135 件");
        assertEquals(45, actualBySize.getOrDefault(3, 0), "L 应为 45 件");
        assertEquals(44, actualBySize.getOrDefault(4, 0), "XL 应为 44 件");
    }

    @Test
    void generate_withMergeThreshold2_keepsTotalAndUsesActualBundles() throws Exception {
        insertUserScenarioData();

        mockMvc.perform(post("/api/cut-sheets/{id}/generate", cutSheetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mergeSmallThreshold\": 2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        List<CutSheetBundle> bundles = cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, cutSheetId));

        Map<Integer, Integer> actualBySize = new HashMap<>();
        int total = 0;
        for (CutSheetBundle b : bundles) {
            int eff = (b.getTargetSize() != null && b.getTargetSize() > 0) ? b.getTargetSize() : (b.getOriginSize() != null ? b.getOriginSize() : b.getSize());
            int pieces = b.getPieces() != null ? b.getPieces() : 0;
            actualBySize.merge(eff, pieces, Integer::sum);
            total += pieces;
        }

        CutSheetCore core = cutSheetCoreMapper.selectById(cutSheetId);
        assertEquals(300, total, "合并后总件数仍应为 300");
        assertNotNull(core, "裁单主表应存在");
        assertEquals(300, core.getActualTotal(), "主表实际总件数应与扎货总件数一致");
        assertEquals(total, actualBySize.values().stream().mapToInt(Integer::intValue).sum(), "尺码汇总应来自实际扎货");
    }

    @Test
    void getDetail_afterGenerate_showsCorrectActualQty() throws Exception {
        insertUserScenarioData();
        mockMvc.perform(post("/api/cut-sheets/{id}/generate", cutSheetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(get("/api/cut-sheets/{id}", cutSheetId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();

        String json = result.getResponse().getContentAsString();
        List<Map<String, Object>> sizes = JsonPath.read(json, "$.data.sizes");
        assertNotNull(sizes, "sizes 不应为空");
        Map<Integer, Integer> actualBySize = new HashMap<>();
        for (Map<String, Object> s : sizes) {
            Integer size = (Integer) s.get("size");
            Object aq = s.get("actualQty");
            if (size != null && aq != null) {
                actualBySize.put(size, aq instanceof Number ? ((Number) aq).intValue() : Integer.parseInt(aq.toString()));
            }
        }
        assertEquals(76, actualBySize.getOrDefault(1, 0), "详情中 S 的 actualQty 应为 76");
        assertEquals(135, actualBySize.getOrDefault(2, 0), "详情中 M 的 actualQty 应为 135");
        assertEquals(45, actualBySize.getOrDefault(3, 0), "详情中 L 的 actualQty 应为 45");
        assertEquals(44, actualBySize.getOrDefault(4, 0), "详情中 XL 的 actualQty 应为 44");
    }

    @Test
    void createAndGenerate_multiCustomers_createsSeparateCutSheets() throws Exception {
        String body = """
                {
                  "clothNumber": "B-MULTI",
                  "mergeSmallThreshold": 1,
                  "customers": [
                    {
                      "customerName": "客户A",
                      "variantNumber": "A-001",
                      "demands": [
                        {"size": 1, "demandQty": 40},
                        {"size": 2, "demandQty": 60},
                        {"size": 3, "demandQty": 30},
                        {"size": 4, "demandQty": 25}
                      ]
                    },
                    {
                      "customerName": "客户B",
                      "variantNumber": "B-001",
                      "demands": [
                        {"size": 1, "demandQty": 30},
                        {"size": 2, "demandQty": 50},
                        {"size": 3, "demandQty": 25},
                        {"size": 4, "demandQty": 20}
                      ]
                    }
                  ],
                  "sizes": [
                    {"size": 1, "requestedQty": 1},
                    {"size": 2, "requestedQty": 2},
                    {"size": 3, "requestedQty": 1},
                    {"size": 4, "requestedQty": 1}
                  ],
                  "cloths": [
                    {"clothIndex": 1, "plannedPieces": 11},
                    {"clothIndex": 2, "plannedPieces": 12},
                    {"clothIndex": 3, "plannedPieces": 10},
                    {"clothIndex": 4, "plannedPieces": 9},
                    {"clothIndex": 5, "plannedPieces": 8}
                  ]
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/cut-sheets/create-and-generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.count").value(2))
                .andReturn();

        List<String> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.data.ids");
        assertEquals(2, ids.size(), "应生成两张独立裁单");

        CutSheetCore a = cutSheetCoreMapper.selectById(ids.get(0));
        CutSheetCore b = cutSheetCoreMapper.selectById(ids.get(1));
        assertEquals("客户A", a.getCustomer());
        assertEquals("客户B", b.getCustomer());
        assertEquals("A-001", a.getVariantNumber());
        assertEquals("B-001", b.getVariantNumber());
        assertNotEquals(a.getBedNumber(), b.getBedNumber(), "同月床号不应重复");

        List<CutSheetBundle> aBundles = cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, ids.get(0)).orderByAsc(CutSheetBundle::getBundleNo));
        List<CutSheetBundle> bBundles = cutSheetBundleMapper.selectList(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, ids.get(1)).orderByAsc(CutSheetBundle::getBundleNo));
        assertFalse(aBundles.isEmpty(), "客户A裁单应有扎货");
        assertFalse(bBundles.isEmpty(), "客户B裁单应有扎货");
        int maxA = aBundles.stream().mapToInt(CutSheetBundle::getBundleNo).max().orElse(0);
        int minB = bBundles.stream().mapToInt(CutSheetBundle::getBundleNo).min().orElse(0);
        assertTrue(maxA < minB, "客户B扎号应延续客户A之后");
    }

    @Test
    void createAndGenerate_whenGenerateFails_rollsBackWithoutHalfData() throws Exception {
        String clothNo = "ROLLBACK-" + UUID.randomUUID().toString().substring(0, 8);
        String body = """
                {
                  "customer": "回滚客户",
                  "variantNumber": "RB-001",
                  "clothNumber": "%s",
                  "demands": [
                    {"size": 1, "demandQty": 0},
                    {"size": 2, "demandQty": 0}
                  ],
                  "sizes": [
                    {"size": 1, "requestedQty": 1},
                    {"size": 2, "requestedQty": 1}
                  ],
                  "cloths": [
                    {"clothIndex": 1, "plannedPieces": 10}
                  ]
                }
                """.formatted(clothNo);

        MvcResult result = mockMvc.perform(post("/api/cut-sheets/create-and-generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        Integer code = JsonPath.read(result.getResponse().getContentAsString(), "$.code");
        assertNotEquals(200, code, "异常输入不应返回成功");

        List<CutSheetCore> rows = cutSheetCoreMapper.selectList(
                new LambdaQueryWrapper<CutSheetCore>().eq(CutSheetCore::getClothNumber, clothNo));
        assertTrue(rows.isEmpty(), "生成失败后不应留下裁单主表数据");
    }

    @Test
    void updateAndGenerate_whenGenerateFails_rollsBackToPreviousVersion() throws Exception {
        insertUserScenarioData();
        mockMvc.perform(post("/api/cut-sheets/{id}/generate", cutSheetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        int oldBundleCount = cutSheetBundleMapper.selectCount(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, cutSheetId)).intValue();
        assertTrue(oldBundleCount > 0, "更新前应已有扎货");

        String body = """
                {
                  "customer": "修改后客户",
                  "variantNumber": "UP-ERR",
                  "bedNumber": 1,
                  "clothNumber": "会失败的新布号",
                  "demands": [
                    {"size": 1, "demandQty": 0},
                    {"size": 2, "demandQty": 0}
                  ],
                  "sizes": [
                    {"size": 1, "requestedQty": 1},
                    {"size": 2, "requestedQty": 2},
                    {"size": 3, "requestedQty": 1},
                    {"size": 4, "requestedQty": 1}
                  ],
                  "cloths": [
                    {"clothIndex": 1, "plannedPieces": 15},
                    {"clothIndex": 2, "plannedPieces": 16},
                    {"clothIndex": 3, "plannedPieces": 14},
                    {"clothIndex": 4, "plannedPieces": 15}
                  ]
                }
                """;

        MvcResult result = mockMvc.perform(put("/api/cut-sheets/{id}/update-and-generate", cutSheetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        Integer code = JsonPath.read(result.getResponse().getContentAsString(), "$.code");
        assertNotEquals(200, code, "异常输入不应返回成功");

        CutSheetCore core = cutSheetCoreMapper.selectById(cutSheetId);
        assertNotNull(core, "裁单主表应仍存在");
        assertEquals("布A", core.getClothNumber(), "失败后应回滚为原布号");

        int bundleCount = cutSheetBundleMapper.selectCount(
                new LambdaQueryWrapper<CutSheetBundle>().eq(CutSheetBundle::getCutSheetId, cutSheetId)).intValue();
        assertEquals(oldBundleCount, bundleCount, "失败后应保留更新前的扎货数据");
    }

    /**
     * 直接测试 Controller 的输入组装逻辑：用与 Controller 相同的组装方式构建 input，验证 generate 输出。
     */
    @Test
    void controllerInputAssembly_producesCorrectOutput() {
        List<CutSheetSize> sizes = Arrays.asList(
                createSize(1, 1), createSize(2, 2), createSize(3, 1), createSize(4, 1));
        List<CutSheetDemand> demands = Arrays.asList(
                createDemand(1, 76), createDemand(2, 135), createDemand(3, 45), createDemand(4, 44));
        List<CutSheetCloth> cloths = Arrays.asList(
                createCloth(1, 15), createCloth(2, 16), createCloth(3, 14), createCloth(4, 15));

        BundleGenerateInput input = assembleInputLikeController(sizes, demands, cloths);
        BundleGenerateOutput output = bundleGenerateService.generate(input);

        assertNotNull(output.getBundles());
        int total = output.getBundles().stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();
        assertEquals(300, total);

        Map<Integer, Integer> bySize = new HashMap<>();
        for (BundleGenerateOutput.BundleRow b : output.getBundles()) {
            int eff = b.getTargetSize() > 0 ? b.getTargetSize() : b.getOriginSize();
            bySize.merge(eff, b.getPieces(), Integer::sum);
        }
        assertEquals(76, bySize.getOrDefault(1, 0), "S 应为 76");
        assertEquals(135, bySize.getOrDefault(2, 0), "M 应为 135");
        assertEquals(45, bySize.getOrDefault(3, 0), "L 应为 45");
        assertEquals(44, bySize.getOrDefault(4, 0), "XL 应为 44");
    }

    private CutSheetSize createSize(int size, int requestedQty) {
        CutSheetSize s = new CutSheetSize();
        s.setSize(size);
        s.setRequestedQty(requestedQty);
        return s;
    }

    private CutSheetDemand createDemand(int size, int demandQty) {
        CutSheetDemand d = new CutSheetDemand();
        d.setSize(size);
        d.setDemandQty(BigDecimal.valueOf(demandQty));
        return d;
    }

    private CutSheetCloth createCloth(int clothIndex, int plannedPieces) {
        CutSheetCloth c = new CutSheetCloth();
        c.setClothIndex(clothIndex);
        c.setPlannedPieces(plannedPieces);
        return c;
    }

    /** 与 CutSheetController.generate 完全相同的输入组装逻辑 */
    private BundleGenerateInput assembleInputLikeController(
            List<CutSheetSize> sizes, List<CutSheetDemand> demands, List<CutSheetCloth> cloths) {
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
                if (d.getSize() == null) continue;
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
        input.setSizes(new ArrayList<>(sizeMap.values()));
        input.getSizes().sort(Comparator.comparingInt(BundleGenerateInput.SizeQty::getSize));
        input.setCloths(cloths.stream().map(c -> {
            BundleGenerateInput.ClothPieces p = new BundleGenerateInput.ClothPieces();
            p.setClothIndex(c.getClothIndex() != null ? c.getClothIndex() : 0);
            p.setPlannedPieces(c.getPlannedPieces() != null ? c.getPlannedPieces() : 0);
            return p;
        }).collect(java.util.stream.Collectors.toList()));
        return input;
    }
}
