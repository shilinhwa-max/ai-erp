package com.aierp.module.ai.mapper;

import com.aierp.module.ai.entity.AiModelSettingEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 模型设置（单行配置）。
 */
@Mapper
public interface AiModelSettingMapper extends BaseMapper<AiModelSettingEntity> {
}
