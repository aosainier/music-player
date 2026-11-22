package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    /** 会话建立、刷新和撤销统一先锁账号，确保与密码更新串行。 */
    @Select("SELECT * FROM `user` WHERE id = #{id} FOR UPDATE")
    User selectForSessionUpdate(@Param("id") Long id);


}