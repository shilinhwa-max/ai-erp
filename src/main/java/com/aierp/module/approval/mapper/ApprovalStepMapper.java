package com.aierp.module.approval.mapper;

import com.aierp.module.approval.entity.ApprovalStepEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ApprovalStepMapper extends BaseMapper<ApprovalStepEntity> {

    @Select("SELECT * FROM approval_step WHERE process_id = #{processId} ORDER BY step_no")
    List<ApprovalStepEntity> findByProcessId(@Param("processId") Long processId);
}
