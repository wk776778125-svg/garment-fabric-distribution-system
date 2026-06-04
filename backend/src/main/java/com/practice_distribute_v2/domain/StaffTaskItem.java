package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("staff_task_item")
public class StaffTaskItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String staffTaskId;
    private String cutSheetId;
    private Long customerId;
    private Long bundleId;
    private Integer bundleNo;
    private Integer size;
    private Integer pieces;
    private Boolean isSplit;
}
