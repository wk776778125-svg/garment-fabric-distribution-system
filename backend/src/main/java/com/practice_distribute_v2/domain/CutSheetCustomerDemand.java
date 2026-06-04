package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("cut_sheet_customer_demand")
public class CutSheetCustomerDemand {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String cutSheetId;
    private Long cutSheetCustomerId;
    private Integer size;
    private BigDecimal demandQty;
    private BigDecimal demandRatio;
}
