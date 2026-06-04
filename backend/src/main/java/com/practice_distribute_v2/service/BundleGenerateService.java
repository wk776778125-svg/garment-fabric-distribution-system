package com.practice_distribute_v2.service;

import com.practice_distribute_v2.dto.BundleGenerateInput;
import com.practice_distribute_v2.dto.BundleGenerateOutput;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 扎货明细生成 - 纯逻辑（LeetCode 风格）
 * -------------------------------------------------------------------------
 * 题目：根据图纸尺码件数与每条布能裁件数，生成扎号-尺码-件数（扎货明细）。
 *
 * 输入 BundleGenerateInput:
 *   - sizes: List&lt;SizeQty&gt;  图纸各尺码件数，SizeQty(size, requestedQty)
 *   - cloths: List&lt;ClothPieces&gt;  每条布能裁件数，ClothPieces(clothIndex, plannedPieces)
 *
 * 输出 BundleGenerateOutput:
 *   - bundles: List&lt;BundleRow&gt;  扎货列表，BundleRow(bundleNo, size, pieces, clothIndex, isSplit)
 *   - actualTotal: int  扎货总件数（所有 pieces 之和），用于回写裁单主表
 *   - actualQtyBySize: List&lt;SizeQty&gt;  各尺码实际件数（按尺码汇总），用于回写 cut_sheet_size.actual_qty
 *
 * 约束/约定由业务决定，例如：扎号全局自增、每布件数守恒等，在 generate(..) 内实现即可。
 */
@Service
public class BundleGenerateService {

    /**
     * 根据输入生成扎货明细。
     *
     * @param input 图纸尺码件数(sizes) + 每条布件数(cloths)
     * @return 扎货列表(bundles) + actualTotal + actualQtyBySize；若输入无效可返回空列表与 0
     */
    public BundleGenerateOutput generate(BundleGenerateInput input) {
        if (input == null || input.getSizes() == null || input.getCloths() == null) {
            return emptyOutput();
        }
        if (input.getSizes().isEmpty() || input.getCloths().isEmpty()) {
            return emptyOutput();
        }

        // ========== 1. 计算每个尺码当前实际件数 & 实际总件数 ==========
        // 总层数 = 每条布能生产件数之和（录入时的“每条布件数”）
        int totalLayers = input.getCloths().stream()
                .mapToInt(c -> Math.max(0, c.getPlannedPieces()))
                .sum();
        if (totalLayers <= 0) {
            throw new IllegalArgumentException("每条布生产件数之和必须大于 0");
        }

        // 内部计算结构
        class SizeCalc {
            int size;
            int patternQty;        // 图纸件数（单层）
            int currentActual;     // 当前实际件数 = 总层数 * 图纸件数
            double demandBase;     // 客户需求“基数”（件数或比例）
            double share;          // 尺码占比
            double desired;        // 理论应裁件数
            double diff;           // 缺失(>0)/多余(<0)
        }

        List<SizeCalc> sizeCalcs = new ArrayList<>();
        for (BundleGenerateInput.SizeQty s : input.getSizes()) {
            SizeCalc sc = new SizeCalc();
            sc.size = s.getSize();
            sc.patternQty = Math.max(0, s.getRequestedQty());
            sc.currentActual = totalLayers * sc.patternQty;
            sizeCalcs.add(sc);
        }

        int actualTotal = sizeCalcs.stream()
                .mapToInt(sc -> sc.currentActual)
                .sum();
        if (actualTotal <= 0) {
            throw new IllegalArgumentException("根据图纸与布层数计算得到的总件数应大于 0");
        }

        // 多客户同床时，前端会同时传 customers。
        // 算法第一步不区分客户，先把所有客户同尺码需求合并，用“总需求”决定整床货的改码方向。
        Map<Integer, BigDecimal> customerDemandBySize = aggregateCustomerDemandBySize(input);

        // ========== 2. 计算客户需求占比 & 每个尺码实际需求件数 ==========
        double sumDemandBase = 0.0;
        for (int i = 0; i < sizeCalcs.size(); i++) {
            SizeCalc sc = sizeCalcs.get(i);
            BundleGenerateInput.SizeQty in = input.getSizes().get(i);
            double base = 0.0;
            BigDecimal customerDemand = customerDemandBySize.get(sc.size);
            BigDecimal dq = customerDemand != null ? customerDemand : in.getDemandQty();
            BigDecimal dr = customerDemand != null ? null : in.getDemandRatio();
            if (dq != null && dq.compareTo(BigDecimal.ZERO) > 0) {
                base = dq.doubleValue();
            } else if (dr != null && dr.compareTo(BigDecimal.ZERO) > 0) {
                base = dr.doubleValue();
            }
            sc.demandBase = base;
            sumDemandBase += base;
        }

        if (sumDemandBase <= 0) {
            throw new IllegalArgumentException("客户需求未填写或全部为 0，无法计算尺码占比");
        }

        double actualTotalDouble = actualTotal;
        for (SizeCalc sc : sizeCalcs) {
            sc.share = sc.demandBase / sumDemandBase;
            sc.desired = actualTotalDouble * sc.share;
            sc.diff = sc.desired - sc.currentActual;
        }

        // ========== 3. 合法性检查 + 记录改码计划（大码补小码） ==========
        // 图三规则：有 surplus 的大码按尺码从小到大处理，使相邻尺码优先补足（L→M 先于 XL→S）。
        // 注意：这里计算的是“哪些尺码之间发生改码、每种改多少件”，还没有落到具体哪一条布。
        // 设计目标是减少改码关系数量，让裁货师傅少换图纸、少做重新裁剪动作。
        sizeCalcs.sort(Comparator.comparingInt(sc -> sc.size));
        Map<Integer, Map<Integer, Integer>> changePlans = new HashMap<>();

        List<Integer> surplusIndices = new ArrayList<>();
        for (int i = 0; i < sizeCalcs.size(); i++) {
            if (sizeCalcs.get(i).diff < 0) surplusIndices.add(i);
        }
        surplusIndices.sort(Comparator.comparingInt(i -> sizeCalcs.get(i).size));

        for (int i : surplusIndices) {
            SizeCalc big = sizeCalcs.get(i);
            double surplusD = -big.diff;
            int surplusInt = (int) Math.round(surplusD);
            if (surplusInt <= 0) continue;

            // 相邻优先：从 i-1 开始依次补足，每次尽量满足一个目标（不按比例瓜分）。
            // 例如 L 多、M 缺时优先 L→M，而不是立刻用 XL 跨多个尺码去补。
            List<int[]> targets = new ArrayList<>();
            double surplusRem = surplusD;
            for (int j = i - 1; j >= 0 && surplusRem > 1e-6; j--) {
                SizeCalc small = sizeCalcs.get(j);
                if (small.diff <= 0) continue;
                double need = small.diff;
                double used = Math.min(need, surplusRem);
                small.diff -= used;
                surplusRem -= used;
                if (used > 1e-6) {
                    targets.add(new int[]{small.size, (int) Math.floor(used), (int) ((used - Math.floor(used)) * 1000)});
                }
            }
            big.diff = -surplusRem;

            // 最大余数法：上面 used 是小数，落库必须是整数件。
            // 先向下取整，再把剩余件数补给小数部分最大的目标，保证 sum(usedInt) = surplusInt。
            int sumFloors = targets.stream().mapToInt(t -> t[1]).sum();
            int toAdd = surplusInt - sumFloors;
            targets.sort((a, b) -> Integer.compare(b[2], a[2]));
            for (int k = 0; k < toAdd && k < targets.size(); k++) {
                targets.get(k)[1]++;
            }
            for (int[] t : targets) {
                if (t[1] > 0) {
                    changePlans.computeIfAbsent(big.size, k -> new LinkedHashMap<>())
                            .merge(t[0], t[1], Integer::sum);
                }
            }
        }

        double eps = 1e-6;
        if (!sizeCalcs.stream().allMatch(sc -> Math.abs(sc.diff) <= eps)) {
            throw new IllegalStateException("裁单录入信息有问题：尺码缺失/多余无法通过更大尺码补足");
        }

        // ========== 4. 每条布各尺码件数 & 按布分配改码来源 ==========
        int sizeCount = sizeCalcs.size();
        int clothCount = input.getCloths().size();
        int[][] clothSizePieces = new int[clothCount][sizeCount];
        for (int c = 0; c < clothCount; c++) {
            int layers = Math.max(0, input.getCloths().get(c).getPlannedPieces());
            for (int s = 0; s < sizeCount; s++) {
                clothSizePieces[c][s] = layers * sizeCalcs.get(s).patternQty;
            }
        }

        // clothIdx -> sizeIdx -> List of (toSize, pieces) 改码分配。
        // changePlans 只说明“大尺码要改给小尺码多少件”，这里才具体落到“哪条布、哪个原尺码”的区域。
        @SuppressWarnings("unchecked")
        List<int[]>[][] clothChangeList = new List[clothCount][sizeCount];
        for (int c = 0; c < clothCount; c++) {
            for (int s = 0; s < sizeCount; s++) {
                clothChangeList[c][s] = new ArrayList<>();
            }
        }

        for (int s = 0; s < sizeCount; s++) {
            int fromSize = sizeCalcs.get(s).size;
            Map<Integer, Integer> plan = changePlans.get(fromSize);
            if (plan == null || plan.isEmpty()) continue;

            int desired = (int) Math.round(sizeCalcs.get(s).desired);
            int keepRemain = desired;
            int[] changeableByCloth = new int[clothCount];
            for (int c = 0; c < clothCount; c++) {
                int total = clothSizePieces[c][s];
                int keep = Math.min(keepRemain, total);
                keepRemain -= keep;
                changeableByCloth[c] = total - keep;
            }

            // 改码来源：从布1开始拿（布1→布2→布3→布4），保留的从上布开始。
            // 改码目标顺序：大码优先（先改给 L，再 M，再 S）。
            // 这样生成出的未归位明细更接近现场师傅从上往下拿布、再处理剩余改码区域的习惯。
            for (Map.Entry<Integer, Integer> e : plan.entrySet().stream()
                    .sorted((a, b) -> Integer.compare(b.getKey(), a.getKey()))
                    .collect(Collectors.toList())) {
                int toSize = e.getKey();
                int need = e.getValue();
                for (int c = 0; c < clothCount && need > 0; c++) {
                    int take = Math.min(need, changeableByCloth[c]);
                    if (take > 0) {
                        clothChangeList[c][s].add(new int[]{toSize, take});
                        changeableByCloth[c] -= take;
                        need -= take;
                    }
                }
            }
        }

        // ========== 5. 生成扎货（暂不分配扎号）：尺码优先→布序（先 S→M→L→XL，每尺码内按布 1→4） ==========
        List<BundleGenerateOutput.BundleRow> bundles = new ArrayList<>();

        for (int s = 0; s < sizeCount; s++) {
            int originSize = sizeCalcs.get(s).size;
            for (int c = 0; c < clothCount; c++) {
                int clothIndex = input.getCloths().get(c).getClothIndex();
                int total = clothSizePieces[c][s];
                if (total <= 0) continue;

                List<int[]> changes = clothChangeList[c][s];
                int changeTotal = changes.stream().mapToInt(x -> x[1]).sum();
                int keepPieces = total - changeTotal;

                if (changeTotal == 0) {
                    addBundle(bundles, 0, originSize, 0, keepPieces, clothIndex, false);
                } else if (keepPieces == 0 && changes.size() == 1) {
                    addBundle(bundles, 0, originSize, changes.get(0)[0], total, clothIndex, false);
                } else {
                    if (keepPieces > 0) {
                        addBundle(bundles, 0, originSize, 0, keepPieces, clothIndex, true);
                    }
                    for (int[] ch : changes) {
                        if (ch[1] > 0) {
                            addBundle(bundles, 0, originSize, ch[0], ch[1], clothIndex, true);
                        }
                    }
                }
            }
        }

        // ========== 5.5 多客户分配：正式扎号前标记每扎归属客户 ==========
        // 多客户切分必须发生在正式扎号之前，因为客户 A 结束后，客户 B 的扎号要继续往后排。
        // 如果先生成每个客户自己的扎号，再拼回同一床货，现场标签就容易重复从 1 开始。
        if (input.getCustomers() != null && !input.getCustomers().isEmpty()) {
            bundles = assignCustomers(bundles, input.getCustomers(), actualTotal, sizeCalcs.stream()
                    .map(sc -> sc.size)
                    .collect(Collectors.toList()));
        }

        // ========== 5.6 合并小扎货（在分配扎号之前）：件数 ≤ 阈值的扎合并到同布同原尺码的大扎 ==========
        // 合并口径：合并后以实际扎货为准，只保证总件数不变，不再强行维持原目标尺码统计完全一致。
        int threshold = input.getMergeSmallBundleThreshold() != null && input.getMergeSmallBundleThreshold() > 0
                ? input.getMergeSmallBundleThreshold() : 0;
        if (threshold > 0) {
            bundles = mergeSmallBundles(bundles, threshold);
        }

        // ========== 5.7 分配扎号：单客户按尺码，多客户按客户→尺码，连续编号 1,2,3,... ==========
        // 扎号是最终打印标签的重要字段，因此必须等改码、客户切分、小扎合并都确定之后再生成。
        List<Integer> sizeOrder = sizeCalcs.stream().map(sc -> sc.size).collect(Collectors.toList());
        renumberBundles(bundles, sizeOrder);

        // ========== 6. 输出：按扎货汇总实际件数（改码后各尺码实际件数） ==========
        int expectedTotal = sizeCalcs.stream().mapToInt(sc -> sc.currentActual).sum();
        Map<Integer, Integer> actualBySize = new HashMap<>();
        int totalFromBundles = 0;
        for (BundleGenerateOutput.BundleRow row : bundles) {
            int effectiveSize = row.getTargetSize() > 0 ? row.getTargetSize() : row.getOriginSize();
            actualBySize.merge(effectiveSize, row.getPieces(), Integer::sum);
            totalFromBundles += row.getPieces();
        }
        if (totalFromBundles != expectedTotal) {
            throw new IllegalStateException("扎货总件数(" + totalFromBundles + ")与图纸×布层数(" + expectedTotal + ")不一致，存在逻辑错误");
        }
        List<BundleGenerateOutput.SizeQty> actualQtyBySize = new ArrayList<>();
        for (SizeCalc sc : sizeCalcs) {
            BundleGenerateOutput.SizeQty sq = new BundleGenerateOutput.SizeQty();
            sq.setSize(sc.size);
            sq.setActualQty(actualBySize.getOrDefault(sc.size, 0));
            actualQtyBySize.add(sq);
        }

        BundleGenerateOutput out = new BundleGenerateOutput();
        out.setBundles(bundles);
        out.setActualTotal(totalFromBundles);
        out.setActualQtyBySize(actualQtyBySize);
        return out;
    }

    private static Map<Integer, BigDecimal> aggregateCustomerDemandBySize(BundleGenerateInput input) {
        Map<Integer, BigDecimal> result = new HashMap<>();
        if (input.getCustomers() == null || input.getCustomers().isEmpty()) {
            return result;
        }
        for (BundleGenerateInput.CustomerDemand customer : input.getCustomers()) {
            if (customer.getDemands() == null) continue;
            for (BundleGenerateInput.CustomerSizeDemand demand : customer.getDemands()) {
                if (demand == null) continue;
                BigDecimal base = demand.getDemandQty();
                if (base == null || base.compareTo(BigDecimal.ZERO) <= 0) {
                    base = demand.getDemandRatio();
                }
                if (base != null && base.compareTo(BigDecimal.ZERO) > 0) {
                    result.merge(demand.getSize(), base, BigDecimal::add);
                }
            }
        }
        return result;
    }

    private static List<BundleGenerateOutput.BundleRow> assignCustomers(
            List<BundleGenerateOutput.BundleRow> bundles,
            List<BundleGenerateInput.CustomerDemand> customers,
            int actualTotal,
            List<Integer> sizeOrder) {
        if (bundles == null || bundles.isEmpty() || customers == null || customers.isEmpty()) {
            return bundles;
        }
        List<BundleGenerateInput.CustomerDemand> orderedCustomers = customers.stream()
                .sorted(Comparator.comparingInt(BundleGenerateInput.CustomerDemand::getCustomerOrder))
                .collect(Collectors.toList());
        double totalDemand = orderedCustomers.stream()
                .flatMap(c -> c.getDemands() == null ? new ArrayList<BundleGenerateInput.CustomerSizeDemand>().stream() : c.getDemands().stream())
                .map(BundleGenerateService::customerDemandBase)
                .filter(Objects::nonNull)
                .mapToDouble(BigDecimal::doubleValue)
                .sum();
        if (totalDemand <= 0) {
            return bundles;
        }
        // 如果实际裁出总件数和客户原始需求总件数不一致，就按比例缩放客户需求。
        // 最后一个客户不再复杂计算，直接接收剩余货物，避免四舍五入导致总件数漏一件或多一件。
        double scale = actualTotal / totalDemand;

        Map<Integer, List<BundleGenerateOutput.BundleRow>> rowsBySize = new LinkedHashMap<>();
        for (Integer size : sizeOrder) {
            rowsBySize.put(size, new ArrayList<>());
        }
        for (BundleGenerateOutput.BundleRow row : bundles) {
            int effectiveSize = effectiveSize(row);
            rowsBySize.computeIfAbsent(effectiveSize, k -> new ArrayList<>()).add(row);
        }

        List<BundleGenerateOutput.BundleRow> assigned = new ArrayList<>();
        for (Map.Entry<Integer, List<BundleGenerateOutput.BundleRow>> entry : rowsBySize.entrySet()) {
            int size = entry.getKey();
            List<BundleGenerateOutput.BundleRow> sourceRows = entry.getValue();
            if (sourceRows.isEmpty()) continue;
            int rowIndex = 0;
            int offsetInRow = 0;
            int remainingForSize = sourceRows.stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();

            for (int customerIndex = 0; customerIndex < orderedCustomers.size(); customerIndex++) {
                BundleGenerateInput.CustomerDemand customer = orderedCustomers.get(customerIndex);
                int targetPieces;
                if (customerIndex == orderedCustomers.size() - 1) {
                    targetPieces = remainingForSize;
                } else {
                    targetPieces = (int) Math.round(customerDemandForSize(customer, size).doubleValue() * scale);
                    targetPieces = Math.max(0, Math.min(targetPieces, remainingForSize));
                }

                int need = targetPieces;
                while (need > 0 && rowIndex < sourceRows.size()) {
                    BundleGenerateOutput.BundleRow current = sourceRows.get(rowIndex);
                    int available = current.getPieces() - offsetInRow;
                    int take = Math.min(available, need);
                    // 客户边界落在某一扎中间时，需要把这一扎拆成两段归属不同客户；
                    // 后续 renumberBundles 会重新生成正式扎号，因此这里暂时只保留“拆分后的一段”。
                    BundleGenerateOutput.BundleRow copy = copyRow(current, take);
                    copy.setCustomerId(customer.getCustomerId());
                    copy.setCustomerOrder(customer.getCustomerOrder());
                    copy.setSplit(current.isSplit() || take != current.getPieces());
                    assigned.add(copy);

                    need -= take;
                    remainingForSize -= take;
                    offsetInRow += take;
                    if (offsetInRow >= current.getPieces()) {
                        rowIndex++;
                        offsetInRow = 0;
                    }
                }
            }
        }
        return assigned;
    }

    private static BigDecimal customerDemandForSize(BundleGenerateInput.CustomerDemand customer, int size) {
        if (customer.getDemands() == null) {
            return BigDecimal.ZERO;
        }
        return customer.getDemands().stream()
                .filter(d -> d != null && d.getSize() == size)
                .map(BundleGenerateService::customerDemandBase)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal customerDemandBase(BundleGenerateInput.CustomerSizeDemand demand) {
        if (demand == null) return null;
        if (demand.getDemandQty() != null && demand.getDemandQty().compareTo(BigDecimal.ZERO) > 0) {
            return demand.getDemandQty();
        }
        if (demand.getDemandRatio() != null && demand.getDemandRatio().compareTo(BigDecimal.ZERO) > 0) {
            return demand.getDemandRatio();
        }
        return null;
    }

    private static int effectiveSize(BundleGenerateOutput.BundleRow row) {
        return row.getTargetSize() > 0 ? row.getTargetSize() : row.getOriginSize();
    }

    private static BundleGenerateOutput.BundleRow copyRow(BundleGenerateOutput.BundleRow row, int pieces) {
        BundleGenerateOutput.BundleRow copy = new BundleGenerateOutput.BundleRow();
        copy.setBundleNo(row.getBundleNo());
        copy.setCustomerId(row.getCustomerId());
        copy.setCustomerOrder(row.getCustomerOrder());
        copy.setOriginSize(row.getOriginSize());
        copy.setTargetSize(row.getTargetSize());
        copy.setPieces(pieces);
        copy.setClothIndex(row.getClothIndex());
        copy.setSplit(row.isSplit());
        return copy;
    }

    /**
     * 合并小扎货：改码扎的小扎合并到扎号最小的改码扎（图三：扎16-1+扎17-15→扎16）；
     * 原尺码扎的小扎合并到同布同尺码的大扎。合并后保留原扎号。
     */
    private static List<BundleGenerateOutput.BundleRow> mergeSmallBundles(
            List<BundleGenerateOutput.BundleRow> bundles, int threshold) {
        if (bundles == null || bundles.isEmpty()) return bundles;

        // 按 (originSize, clothIndex) 分组，同布同原尺码才能合并；key 顺序保证输出为 S→M→L→XL、每尺码内布 1→4
        Map<String, List<BundleGenerateOutput.BundleRow>> groups = new LinkedHashMap<>();
        for (BundleGenerateOutput.BundleRow row : bundles) {
            String key = row.getOriginSize() + "_" + row.getClothIndex();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }

        List<BundleGenerateOutput.BundleRow> result = new ArrayList<>();
        for (List<BundleGenerateOutput.BundleRow> group : groups.values()) {
            List<BundleGenerateOutput.BundleRow> small = new ArrayList<>();
            List<BundleGenerateOutput.BundleRow> large = new ArrayList<>();
            for (BundleGenerateOutput.BundleRow row : group) {
                if (row.getPieces() <= threshold) {
                    small.add(row);
                } else {
                    large.add(row);
                }
            }
            if (!small.isEmpty() && !large.isEmpty()) {
                BundleGenerateOutput.BundleRow target = large.stream()
                        .max(Comparator.comparingInt(BundleGenerateOutput.BundleRow::getPieces))
                        .orElse(large.get(0));
                target.setPieces(target.getPieces() + small.stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum());
                result.addAll(large);
            } else if (large.isEmpty() && group.size() > 1) {
                BundleGenerateOutput.BundleRow target = group.stream()
                        .max(Comparator.comparingInt(BundleGenerateOutput.BundleRow::getPieces))
                        .orElse(group.get(0));
                int mergedPieces = group.stream().mapToInt(BundleGenerateOutput.BundleRow::getPieces).sum();
                target.setPieces(mergedPieces);
                result.add(target);
            } else {
                result.addAll(group);
            }
        }
        return result;
    }

    /**
     * 按 S→M→L→XL、每尺码内按布 1→4 顺序分配扎号 1,2,3,...
     */
    private static void renumberBundles(List<BundleGenerateOutput.BundleRow> bundles, List<Integer> sizeOrder) {
        Map<Integer, Integer> sizeToOrder = new HashMap<>();
        for (int i = 0; i < sizeOrder.size(); i++) {
            sizeToOrder.put(sizeOrder.get(i), i);
        }
        boolean hasCustomers = bundles.stream().anyMatch(r -> r.getCustomerId() != null);
        bundles.sort(Comparator
                .comparingInt((BundleGenerateOutput.BundleRow r) -> hasCustomers ? r.getCustomerOrder() : 0)
                .thenComparingInt(r -> sizeToOrder.getOrDefault(r.getOriginSize(), 0))
                .thenComparingInt(BundleGenerateOutput.BundleRow::getClothIndex)
                .thenComparingInt(BundleGenerateOutput.BundleRow::getTargetSize));
        for (int i = 0; i < bundles.size(); i++) {
            bundles.get(i).setBundleNo(i + 1);
        }
    }

    private static void addBundle(List<BundleGenerateOutput.BundleRow> bundles, int bundleNo, int originSize,
                                  int targetSize, int pieces, int clothIndex, boolean isSplit) {
        BundleGenerateOutput.BundleRow row = new BundleGenerateOutput.BundleRow();
        row.setBundleNo(bundleNo);
        row.setOriginSize(originSize);
        row.setTargetSize(targetSize);
        row.setPieces(pieces);
        row.setClothIndex(clothIndex);
        row.setSplit(isSplit);
        bundles.add(row);
    }

    private static BundleGenerateOutput emptyOutput() {
        BundleGenerateOutput out = new BundleGenerateOutput();
        out.setBundles(new ArrayList<>());
        out.setActualTotal(0);
        out.setActualQtyBySize(new ArrayList<>());
        return out;
    }
}
