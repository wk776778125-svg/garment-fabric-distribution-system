package com.practice_distribute_v2.dto;

import lombok.Data;

@Data
public class BundleItem {
    /** 多客户场景下扎货归属客户 */
    private Long customerId;
    private Integer bundleNo;
    /**
     * 展示用尺码：按尺码查看时建议用 targetSize(有则优先)，否则用 originSize。
     * 为兼容旧前端，仍保留该字段。
     */
    private Integer size;
    /** 原始尺码（未归位） */
    private Integer originSize;
    /** 目标尺码（归位后；空表示未归位） */
    private Integer targetSize;
    private Integer pieces;
    private Integer clothIndex;
}
