package com.practice_distribute_v2.dto;

import lombok.Data;

import java.util.List;

@Data
public class CutSheetCreateRequest {
    private String customer;
    private String variantNumber;
    private Integer bedNumber;
    private String clothNumber;
    /** 用户需求：每个尺码的件数或比例（二选一或都填） */
    private List<DemandItem> demands;
    /** 多客户需求；为空时使用 customer/bedNumber/demands 自动包装成单客户 */
    private List<CustomerItem> customers;
    /** 图纸上每个尺码件数 */
    private List<SizeItem> sizes;
    /** 每条布的生产件数 */
    private List<ClothItem> cloths;
    /** 创建后立即生成扎货时使用：件数小于等于该阈值的小扎会被合并；空或0表示不合并 */
    private Integer mergeSmallThreshold;

    @Data
    public static class DemandItem {
        private Integer size;
        /** 件数或比例，可填整数或小数 */
        private java.math.BigDecimal demandQty;
        private java.math.BigDecimal demandRatio;
    }

    @Data
    public static class CustomerItem {
        private String customerName;
        /** 多客户共享一床货时，每个客户可有自己的款号 */
        private String variantNumber;
        private Integer bedNumber;
        private List<DemandItem> demands;
    }

    @Data
    public static class SizeItem {
        private Integer size;
        private Integer requestedQty;
        private Integer actualQty;
        /** 预期件数（来自需求，用于展示） */
        private Integer expectedQty;
    }

    @Data
    public static class ClothItem {
        private Integer clothIndex;
        private Integer plannedPieces;
    }
}
