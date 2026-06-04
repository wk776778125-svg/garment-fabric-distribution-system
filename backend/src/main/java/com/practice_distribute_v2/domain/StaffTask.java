package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("staff_task")
public class StaffTask {

    @TableId
    private String id;

    private String staffId;
    private String cutSheetId;
    private Long customerId;
    private String variantNumber;
    private Integer bedNumber;
    private String clothNumber;
    private Integer account;
    private String remark;
    /** 0 未完成 1 进行中 2 已完成 */
    private Integer status;
    /** 完成时间（用于按月考勤统计） */
    private LocalDateTime completedAt;
}
