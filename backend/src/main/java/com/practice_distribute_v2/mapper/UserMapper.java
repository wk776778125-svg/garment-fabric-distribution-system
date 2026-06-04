package com.practice_distribute_v2.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.practice_distribute_v2.domain.User;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {
}
