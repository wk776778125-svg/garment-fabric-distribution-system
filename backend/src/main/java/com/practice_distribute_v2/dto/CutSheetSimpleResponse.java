package com.practice_distribute_v2.dto;

import lombok.Data;

import java.util.List;

@Data
public class CutSheetSimpleResponse {
    private String id;
    private String customer;
    private String variantNumber;
    private Integer bedNumber;
    private String clothNumber;
    private Integer requestedTotal;
    private Integer actualTotal;
    private List<CutSheetCreateRequest.CustomerItem> customers;
    private List<CutSheetCreateRequest.DemandItem> demands;
    private List<CutSheetCreateRequest.SizeItem> sizes;
    private List<CutSheetCreateRequest.ClothItem> cloths;
}
