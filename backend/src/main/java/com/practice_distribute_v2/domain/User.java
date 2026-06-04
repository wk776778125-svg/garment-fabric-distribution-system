package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("user")
public class User {

    @TableId
    private String id;

    private String username;

    private String password;

    private String role;

    private String status;
}
