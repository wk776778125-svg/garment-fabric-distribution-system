package com.practice_distribute_v2.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 扎货明细生成 - 输入（LeetCode 风格）
 *
 * 根据「图纸尺码件数」和「每条布能裁件数」生成扎号-尺码-件数。
 */
@Data
public class BundleGenerateInput {

    /**
     * 图纸上各尺码件数（按尺码顺序，与裁床逻辑一致）
     * 例如: [ {size:38, requestedQty:10}, {size:40, requestedQty:20}, {size:42, requestedQty:15} ]
     */
    private List<SizeQty> sizes;

    /**
     * 每条布从上到下能裁的件数（按布序号顺序）
     * 例如: [ {clothIndex:1, plannedPieces:30}, {clothIndex:2, plannedPieces:15} ]
     */
    private List<ClothPieces> cloths;

    /**
     * 多客户需求。为空时按 sizes 中的需求生成单客户扎货。
     */
    private List<CustomerDemand> customers;

    /**
     * 合并小扎货阈值：件数 ≤ 此值的扎货会合并到同布同尺码的大扎中。
     * 0 或 null 表示不合并。例如设为 2 时，1 件、2 件的扎会合并。
     */
    private Integer mergeSmallBundleThreshold;

    /**
     * 图纸上一档：尺码 + 图纸件数 + 客户需求（件数或比例）
     */
    @Data
    public static class SizeQty {
        /**
         * 尺码
         */
        private int size;

        /**
         * 图纸上该尺码件数
         */
        private int requestedQty;

        /**
         * 客户需求件数（可为小数，可为空）
         */
        private BigDecimal demandQty;

        /**
         * 客户需求比例(%)（可为小数，可为空）
         */
        private BigDecimal demandRatio;
    }

    /**
     * 一档布：布序号 + 该布能裁件数
     */
    @Data
    public static class ClothPieces {
        private int clothIndex;
        private int plannedPieces;
    }

    @Data
    public static class CustomerDemand {
        private Long customerId;
        private String customerName;
        private Integer bedNumber;
        private int customerOrder;
        private List<CustomerSizeDemand> demands;
    }

    @Data
    public static class CustomerSizeDemand {
        private int size;
        private BigDecimal demandQty;
        private BigDecimal demandRatio;
    }
}
