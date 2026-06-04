package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("cut_sheet_size")
public class CutSheetSize {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String cutSheetId;
    private Integer size;
    private Integer requestedQty;
    private Integer actualQty;
}
