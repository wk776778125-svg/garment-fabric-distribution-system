package com.practice_distribute_v2.service;

import com.practice_distribute_v2.dto.BundleGenerateInput;
import com.practice_distribute_v2.dto.BundleGenerateOutput;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证改码顺序：先补给大码再补给小码（XL→L 优先于 XL→S）
 */
class BundleGenerateServiceTest {

    private final BundleGenerateService service = new BundleGenerateService();

    @Test
    void xlChangeOrder_largeSizeFirst() {
        // 图纸：S-1, M-2, L-1, XL-1
        // 三条布：1-15, 2-14, 3-13
        // 需求：S-67, M-66, L-55, XL-22
        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(List.of(
                sizeQty(1, 1, 67),   // S
                sizeQty(2, 2, 66),   // M
                sizeQty(3, 1, 55),   // L
                sizeQty(4, 1, 22)   // XL
        ));
        input.setCloths(List.of(
                cloth(1, 15),
                cloth(2, 14),
                cloth(3, 13)
        ));

        BundleGenerateOutput out = service.generate(input);
        assertNotNull(out.getBundles());

        // 正确结果：从布1开始取，大码优先。L 先拿（布2+布3），S 后拿（布3）
        // 关键：S 不应从布2 拿件（L 优先拿布2）
        int lFromCloth2 = 0, lFromCloth3 = 0, sFromCloth2 = 0, sFromCloth3 = 0;
        for (BundleGenerateOutput.BundleRow b : out.getBundles()) {
            if (b.getOriginSize() == 4 && b.getTargetSize() == 3) { // XL→L
                if (b.getClothIndex() == 2) lFromCloth2 += b.getPieces();
                if (b.getClothIndex() == 3) lFromCloth3 += b.getPieces();
            }
            if (b.getOriginSize() == 4 && b.getTargetSize() == 1) { // XL→S
                if (b.getClothIndex() == 2) sFromCloth2 += b.getPieces();
                if (b.getClothIndex() == 3) sFromCloth3 += b.getPieces();
            }
        }
        assertEquals(13, lFromCloth2 + lFromCloth3, "L 应共拿到 13 件");
        assertEquals(7, sFromCloth2 + sFromCloth3, "S 应共拿到 7 件");
        assertEquals(0, sFromCloth2, "S 不应从布2 拿件（L 优先拿布2）");
    }

    /**
     * 用户场景：4条布，预期 S:76 M:135 L:45 XL:44，总300件
     * 图纸单层：S-1 M-2 L-1 XL-1，4布 15+16+14+15=60层 → 每尺码60/120/60/60，总300
     */
    @Test
    void userScenario_expectedTotals() {
        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(List.of(
                sizeQty(1, 1, 76),   // S
                sizeQty(2, 2, 135),  // M
                sizeQty(3, 1, 45),   // L
                sizeQty(4, 1, 44)    // XL
        ));
        input.setCloths(List.of(
                cloth(1, 15),
                cloth(2, 16),
                cloth(3, 14),
                cloth(4, 15)
        ));

        BundleGenerateOutput out = service.generate(input);
        assertNotNull(out.getBundles());

        int total = out.getBundles().stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();
        assertEquals(300, total, "总件数应为300");

        var bySize = new java.util.HashMap<Integer, Integer>();
        for (var b : out.getBundles()) {
            int eff = b.getTargetSize() > 0 ? b.getTargetSize() : b.getOriginSize();
            bySize.merge(eff, b.getPieces(), Integer::sum);
        }
        assertEquals(76, bySize.getOrDefault(1, 0), "S 应为76件");
        assertEquals(135, bySize.getOrDefault(2, 0), "M 应为135件");
        assertEquals(45, bySize.getOrDefault(3, 0), "L 应为45件");
        assertEquals(44, bySize.getOrDefault(4, 0), "XL 应为44件");
    }

    /**
     * 用户场景 + 合并≤2件：合并后总件数不变。同布同原尺码合并可能导致各尺码件数与客户需求有偏差，但不影响。
     */
    @Test
    void userScenario_withMerge() {
        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(List.of(
                sizeQty(1, 1, 76),
                sizeQty(2, 2, 135),
                sizeQty(3, 1, 45),
                sizeQty(4, 1, 44)
        ));
        input.setCloths(List.of(
                cloth(1, 15),
                cloth(2, 16),
                cloth(3, 14),
                cloth(4, 15)
        ));
        input.setMergeSmallBundleThreshold(2);

        BundleGenerateOutput out = service.generate(input);
        assertNotNull(out.getBundles());

        int total = out.getBundles().stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();
        assertEquals(300, total, "合并后总件数仍应为300");
    }

    @Test
    void multiCustomer_assignsCustomerAndKeepsContinuousBundleNos() {
        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(List.of(
                sizeQty(1, 1, 0),
                sizeQty(2, 2, 0),
                sizeQty(3, 1, 0),
                sizeQty(4, 1, 0)
        ));
        input.setCloths(List.of(
                cloth(1, 15),
                cloth(2, 16),
                cloth(3, 14),
                cloth(4, 15)
        ));
        input.setCustomers(List.of(
                customer(101L, 1, demand(1, 40), demand(2, 60), demand(3, 30), demand(4, 25)),
                customer(102L, 2, demand(1, 30), demand(2, 50), demand(3, 25), demand(4, 20))
        ));
        input.setMergeSmallBundleThreshold(1);

        BundleGenerateOutput out = service.generate(input);
        assertNotNull(out.getBundles());

        int total = out.getBundles().stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();
        assertEquals(300, total, "多客户分配后总件数仍应守恒");
        assertTrue(out.getBundles().stream().allMatch(b -> b.getCustomerId() != null), "每一扎都应有客户归属");

        for (int i = 1; i <= out.getBundles().size(); i++) {
            final int no = i;
            assertTrue(out.getBundles().stream().anyMatch(b -> b.getBundleNo() == no), "扎号应连续：" + no);
        }

        int maxCustomerA = out.getBundles().stream()
                .filter(b -> Long.valueOf(101L).equals(b.getCustomerId()))
                .mapToInt(BundleGenerateOutput.BundleRow::getBundleNo)
                .max()
                .orElse(0);
        int minCustomerB = out.getBundles().stream()
                .filter(b -> Long.valueOf(102L).equals(b.getCustomerId()))
                .mapToInt(BundleGenerateOutput.BundleRow::getBundleNo)
                .min()
                .orElse(Integer.MAX_VALUE);
        assertTrue(maxCustomerA < minCustomerB, "客户A扎号应整体排在客户B之前");
    }

    /**
     * 尺码乱序输入：模拟 DB 可能返回非 1,2,3,4 顺序，generate 内部会按 size 排序
     */
    @Test
    void userScenario_sizesOutOfOrder() {
        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(List.of(
                sizeQty(4, 1, 44),   // XL first
                sizeQty(2, 2, 135),  // M
                sizeQty(1, 1, 76),   // S
                sizeQty(3, 1, 45)    // L
        ));
        input.setCloths(List.of(
                cloth(1, 15),
                cloth(2, 16),
                cloth(3, 14),
                cloth(4, 15)
        ));

        BundleGenerateOutput out = service.generate(input);
        assertNotNull(out.getBundles());

        int total = out.getBundles().stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();
        assertEquals(300, total, "尺码乱序时总件数仍应为300");

        var bySize = new java.util.HashMap<Integer, Integer>();
        for (var b : out.getBundles()) {
            int eff = b.getTargetSize() > 0 ? b.getTargetSize() : b.getOriginSize();
            bySize.merge(eff, b.getPieces(), Integer::sum);
        }
        assertEquals(76, bySize.getOrDefault(1, 0), "S 应为76件");
        assertEquals(135, bySize.getOrDefault(2, 0), "M 应为135件");
        assertEquals(45, bySize.getOrDefault(3, 0), "L 应为45件");
        assertEquals(44, bySize.getOrDefault(4, 0), "XL 应为44件");
    }

    /**
     * 用户场景 + 比例需求：用 demandRatio 代替 demandQty
     */
    @Test
    void userScenario_ratioDemand() {
        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(List.of(
                sizeQtyRatio(1, 1, 25.33),   // S ~76
                sizeQtyRatio(2, 2, 45.0),    // M 135
                sizeQtyRatio(3, 1, 15.0),     // L 45
                sizeQtyRatio(4, 1, 14.67)    // XL ~44
        ));
        input.setCloths(List.of(
                cloth(1, 15),
                cloth(2, 16),
                cloth(3, 14),
                cloth(4, 15)
        ));

        BundleGenerateOutput out = service.generate(input);
        assertNotNull(out.getBundles());

        int total = out.getBundles().stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();
        assertEquals(300, total, "总件数应为300");

        var bySize = new java.util.HashMap<Integer, Integer>();
        for (var b : out.getBundles()) {
            int eff = b.getTargetSize() > 0 ? b.getTargetSize() : b.getOriginSize();
            bySize.merge(eff, b.getPieces(), Integer::sum);
        }
        assertEquals(76, bySize.getOrDefault(1, 0), "S 应为76件");
        assertEquals(135, bySize.getOrDefault(2, 0), "M 应为135件");
        assertEquals(45, bySize.getOrDefault(3, 0), "L 应为45件");
        assertEquals(44, bySize.getOrDefault(4, 0), "XL 应为44件");
    }

    private static BundleGenerateInput.SizeQty sizeQty(int size, int requestedQty, int demandQty) {
        BundleGenerateInput.SizeQty q = new BundleGenerateInput.SizeQty();
        q.setSize(size);
        q.setRequestedQty(requestedQty);
        q.setDemandQty(BigDecimal.valueOf(demandQty));
        return q;
    }

    private static BundleGenerateInput.SizeQty sizeQtyRatio(int size, int requestedQty, double demandRatio) {
        BundleGenerateInput.SizeQty q = new BundleGenerateInput.SizeQty();
        q.setSize(size);
        q.setRequestedQty(requestedQty);
        q.setDemandRatio(BigDecimal.valueOf(demandRatio));
        return q;
    }

    private static BundleGenerateInput.ClothPieces cloth(int clothIndex, int plannedPieces) {
        BundleGenerateInput.ClothPieces p = new BundleGenerateInput.ClothPieces();
        p.setClothIndex(clothIndex);
        p.setPlannedPieces(plannedPieces);
        return p;
    }

    private static BundleGenerateInput.CustomerDemand customer(Long id, int order, BundleGenerateInput.CustomerSizeDemand... demands) {
        BundleGenerateInput.CustomerDemand c = new BundleGenerateInput.CustomerDemand();
        c.setCustomerId(id);
        c.setCustomerOrder(order);
        c.setDemands(List.of(demands));
        return c;
    }

    private static BundleGenerateInput.CustomerSizeDemand demand(int size, int demandQty) {
        BundleGenerateInput.CustomerSizeDemand d = new BundleGenerateInput.CustomerSizeDemand();
        d.setSize(size);
        d.setDemandQty(BigDecimal.valueOf(demandQty));
        return d;
    }

    /**
     * 模拟 Controller 的输入组装逻辑：与 CutSheetController.generate 完全相同的组装方式。
     * 验证当 DB 返回正确数据时，generate 输出 S:76 M:135 L:45 XL:44。
     */
    /**
     * 合并≤1件：先合并再分配扎号。布3 XL 的1件合并到同组13件→14件；合并后扎号连续 1-16，无跳号
     */
    @Test
    void tuSan_mergeToZha16_notZha3() {
        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(List.of(
                sizeQty(1, 1, 76), sizeQty(2, 2, 135), sizeQty(3, 1, 45), sizeQty(4, 1, 44)));
        input.setCloths(List.of(cloth(1, 15), cloth(2, 16), cloth(3, 14), cloth(4, 15)));
        input.setMergeSmallBundleThreshold(1);

        BundleGenerateOutput out = service.generate(input);
        var z3 = out.getBundles().stream().filter(b -> b.getBundleNo() == 3).findFirst();
        assertTrue(z3.isPresent(), "扎3 应存在");
        assertEquals(14, z3.get().getPieces(), "扎3(S布3)应保持14件");
        // 合并后扎号连续：共16扎，编号1-16
        assertEquals(16, out.getBundles().size(), "合并后应为16扎");
        for (int i = 1; i <= 16; i++) {
            final int no = i;
            assertTrue(out.getBundles().stream().anyMatch(b -> b.getBundleNo() == no),
                    "扎号应连续，扎" + no + " 应存在");
        }
        // 布3 XL 合并后为14件（原13+1）
        var xlCloth3 = out.getBundles().stream()
                .filter(b -> b.getOriginSize() == 4 && b.getClothIndex() == 3)
                .findFirst();
        assertTrue(xlCloth3.isPresent(), "布3 XL 应存在");
        assertEquals(14, xlCloth3.get().getPieces(), "布3 XL 合并后应为14件");
        int total = out.getBundles().stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();
        assertEquals(300, total, "总件数不变");
    }

    /**
     * 图三结构：L→M 15（扎12），XL→S 16（扎16-1+扎17-15），扎3（S布3原样）应为14件
     */
    @Test
    void tuSan_bundleStructure() {
        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(List.of(
                sizeQty(1, 1, 76), sizeQty(2, 2, 135), sizeQty(3, 1, 45), sizeQty(4, 1, 44)));
        input.setCloths(List.of(cloth(1, 15), cloth(2, 16), cloth(3, 14), cloth(4, 15)));

        BundleGenerateOutput out = service.generate(input);
        // 扎3（S 布3 原样）应为 14 件
        var z3 = out.getBundles().stream().filter(b -> b.getBundleNo() == 3).findFirst();
        assertTrue(z3.isPresent());
        assertEquals(14, z3.get().getPieces(), "扎3应为14件");
        assertEquals(1, z3.get().getOriginSize(), "扎3 应为 S");
        assertTrue(z3.get().getTargetSize() <= 0, "扎3 应为原样不改码");
        // 扎17 应为 15 件 XL→S
        var z17 = out.getBundles().stream().filter(b -> b.getBundleNo() == 17).findFirst();
        assertTrue(z17.isPresent());
        assertEquals(15, z17.get().getPieces());
        assertEquals(1, z17.get().getTargetSize());
    }

    @Test
    void controllerInputAssembly_producesCorrectOutput() {
        // 模拟 Controller 从 DB 读取的数据结构
        List<BundleGenerateInput.SizeQty> sizes = List.of(
                sizeQty(1, 1, 76), sizeQty(2, 2, 135), sizeQty(3, 1, 45), sizeQty(4, 1, 44));
        List<BundleGenerateInput.ClothPieces> cloths = List.of(
                cloth(1, 15), cloth(2, 16), cloth(3, 14), cloth(4, 15));

        BundleGenerateInput input = new BundleGenerateInput();
        input.setSizes(sizes);
        input.setCloths(cloths);

        BundleGenerateOutput output = service.generate(input);
        assertNotNull(output.getBundles());

        int total = output.getBundles().stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();
        assertEquals(300, total, "总件数应为 300");

        var bySize = new java.util.HashMap<Integer, Integer>();
        for (var b : output.getBundles()) {
            int eff = b.getTargetSize() > 0 ? b.getTargetSize() : b.getOriginSize();
            bySize.merge(eff, b.getPieces(), Integer::sum);
        }
        assertEquals(76, bySize.getOrDefault(1, 0), "S 应为 76");
        assertEquals(135, bySize.getOrDefault(2, 0), "M 应为 135");
        assertEquals(45, bySize.getOrDefault(3, 0), "L 应为 45");
        assertEquals(44, bySize.getOrDefault(4, 0), "XL 应为 44");
    }
}
