package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("cut_sheet_customer")
public class CutSheetCustomer {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String cutSheetId;
    private String customerName;
    private Integer bedNumber;
    private Integer customerOrder;
    private Integer requestedTotal;
    private Integer actualTotal;
}
