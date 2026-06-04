package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("cut_sheet_core")
public class CutSheetCore {

    @TableId
    private String id;

    private String customer;
    private LocalDateTime cutTime;
    private String variantNumber;
    private Integer bedNumber;
    private String clothNumber;
    private Integer requestedTotal;
    private Integer actualTotal;
    private Integer state;
    private String remarks;
}
