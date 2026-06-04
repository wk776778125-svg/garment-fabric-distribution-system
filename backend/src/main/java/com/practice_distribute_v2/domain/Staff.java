package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("staff")
public class Staff {

    @TableId
    private String id;

    private String userId;

    private String username;

    private String workNum;

    private String groupNum;

    private java.math.BigDecimal capacityFactor;
}
