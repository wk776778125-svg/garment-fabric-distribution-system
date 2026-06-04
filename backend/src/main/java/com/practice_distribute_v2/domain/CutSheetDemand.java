package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("cut_sheet_demand")
public class CutSheetDemand {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String cutSheetId;
    private Integer size;
    /** 用户需求件数（可填整数或小数） */
    private BigDecimal demandQty;
    /** 用户需求比例(%)（可填整数或小数） */
    private BigDecimal demandRatio;
}
