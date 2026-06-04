package com.practice_distribute_v2.dto;

import lombok.Data;

import java.util.List;

/**
 * 扎货明细生成 - 输出（LeetCode 风格）
 *
 * 返回生成的扎货列表，以及用于回写裁单主表/尺码表的汇总数据。
 */
@Data
public class BundleGenerateOutput {

    /**
     * 生成的扎货明细：扎号、尺码、件数、布序号、是否拆扎。
     * 扎号建议全局自增 1,2,3,...
     */
    private List<BundleRow> bundles;

    /**
     * 扎货总件数（所有 bundles 的 pieces 之和），用于回写 cut_sheet_core.actual_total
     */
    private int actualTotal;

    /**
     * 各尺码实际件数（按尺码汇总），用于回写 cut_sheet_size.actual_qty
     * 与 sizes 顺序一致，或按 size 可对应即可
     */
    private List<SizeQty> actualQtyBySize;

    /** 一扎：扎号、尺码、件数、布序号、是否拆扎 */
    @Data
    public static class BundleRow {
        private int bundleNo;
        /** 多客户场景下扎货归属客户；单客户旧数据可为空 */
        private Long customerId;
        /** 客户顺序；用于多客户扎号排序 */
        private int customerOrder;
        /** 原始尺码（未归位） */
        private int originSize;
        /** 目标尺码（归位后；0 或负数表示未归位） */
        private int targetSize;
        private int pieces;
        private int clothIndex;
        private boolean isSplit;
    }

    /** 尺码 + 件数（用于 actualQtyBySize） */
    @Data
    public static class SizeQty {
        private int size;
        private int actualQty;
    }
}
