package com.aierp.module.approval.mapper;

import com.aierp.module.approval.entity.ApprovalTaskEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ApprovalTaskMapper extends BaseMapper<ApprovalTaskEntity> {

    @Select("SELECT * FROM approval_task WHERE instance_id = #{instanceId} ORDER BY created_at")
    List<ApprovalTaskEntity> findByInstanceId(@Param("instanceId") Long instanceId);
}
