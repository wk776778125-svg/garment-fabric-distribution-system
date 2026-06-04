package com.practice_distribute_v2.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CutSheetListItem {
    private String id;
    private String customer;
    private String variantNumber;
    private Integer bedNumber;
    private String clothNumber;
    private Integer requestedTotal;
    private Integer actualTotal;
    private LocalDateTime cutTime;
    private Integer state;
}
