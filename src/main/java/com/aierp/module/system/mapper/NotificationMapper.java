package com.aierp.module.system.mapper;

import com.aierp.module.system.entity.NotificationEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface NotificationMapper extends BaseMapper<NotificationEntity> {

    @Select("SELECT COUNT(*) FROM sys_notification WHERE user_id = #{userId} AND status = 'unread'")
    int countUnread(@Param("userId") Long userId);

    @Update("UPDATE sys_notification SET status = 'read', read_at = NOW() WHERE user_id = #{userId} AND status = 'unread'")
    int markAllRead(@Param("userId") Long userId);
}
