package com.practice_distribute_v2.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class CutSheetDetailResponse {
    private String id;
    private String customer;
    private String variantNumber;
    private Integer bedNumber;
    private String clothNumber;
    private Integer requestedTotal;
    private Integer actualTotal;
    private LocalDateTime cutTime;
    private Integer state;
    private String remarks;
    private List<CutSheetCreateRequest.CustomerItem> customers;
    private List<CutSheetCreateRequest.DemandItem> demands;
    private List<CutSheetCreateRequest.SizeItem> sizes;
    private List<CutSheetCreateRequest.ClothItem> cloths;
    /** 扎货列表（含 clothIndex，前端按布分组展示） */
    private List<BundleItem> bundles;
}
