package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.system.entity.SysIndustry;
import com.aierp.module.system.entity.SysModule;
import com.aierp.module.system.entity.SysModuleGroup;
import com.aierp.module.system.mapper.SysIndustryMapper;
import com.aierp.module.system.mapper.SysModuleGroupMapper;
import com.aierp.module.system.mapper.SysModuleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 行业方案：行业专用模块包（启用/停用联动分组启用态与模块导航可见性）。
 */
@Service
public class IndustryService {

    private static final String GROUP_PREFIX = "ind-";

    private final SysIndustryMapper industryMapper;
    private final SysModuleGroupMapper groupMapper;
    private final SysModuleMapper moduleMapper;

    public IndustryService(SysIndustryMapper industryMapper, SysModuleGroupMapper groupMapper,
                           SysModuleMapper moduleMapper) {
        this.industryMapper = industryMapper;
        this.groupMapper = groupMapper;
        this.moduleMapper = moduleMapper;
    }

    /** 行业列表（含每行业专用模块清单） */
    public Map<String, Object> list() {
        List<SysIndustry> inds = industryMapper.selectList(
                new LambdaQueryWrapper<SysIndustry>().orderByAsc(SysIndustry::getSortNo));
        if (inds == null) {
            inds = List.of();
        }
        List<SysModule> mods = moduleMapper.selectList(
                new LambdaQueryWrapper<SysModule>().isNotNull(SysModule::getIndustryCode)
                        .orderByAsc(SysModule::getSortNo));
        if (mods == null) {
            mods = List.of();
        }

        List<Map<String, Object>> out = new ArrayList<>();
        int enabledCount = 0;
        for (SysIndustry ind : inds) {
            boolean enabled = ind.getIsEnabled() != null && ind.getIsEnabled() == 1;
            if (enabled) {
                enabledCount++;
            }
            Map<String, Object> im = new LinkedHashMap<>();
            im.put("code", ind.getIndustryCode());
            im.put("name", ind.getName());
            im.put("category", ind.getCategory());
            im.put("icon", ind.getIcon());
            im.put("description", ind.getDescription());
            im.put("enabled", enabled);
            im.put("groupCode", GROUP_PREFIX + ind.getIndustryCode());

            List<Map<String, Object>> items = new ArrayList<>();
            for (SysModule m : mods) {
                if (!ind.getIndustryCode().equals(m.getIndustryCode())) {
                    continue;
                }
                Map<String, Object> mm = new LinkedHashMap<>();
                mm.put("code", m.getModuleCode());
                mm.put("name", m.getName());
                mm.put("template", m.getTemplate());
                mm.put("description", m.getDescription());
                mm.put("visible", m.getIsVisible() != null && m.getIsVisible() == 1);
                items.add(mm);
            }
            im.put("modules", items);
            out.add(im);
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("industries", out);
        root.put("total", out.size());
        root.put("enabledCount", enabledCount);
        return root;
    }

    /** 启用/停用行业：联动分组 is_enabled 与模块 is_visible */
    public Map<String, Object> enable(String code, boolean enabled) {
        SysIndustry ind = industryMapper.selectOne(
                new LambdaQueryWrapper<SysIndustry>().eq(SysIndustry::getIndustryCode, code));
        if (ind == null) {
            throw new BizException(404, "行业不存在");
        }
        ind.setIsEnabled(enabled ? 1 : 0);
        industryMapper.updateById(ind);

        SysModuleGroup g = groupMapper.selectOne(new LambdaQueryWrapper<SysModuleGroup>()
                .eq(SysModuleGroup::getGroupCode, GROUP_PREFIX + code));
        if (g != null) {
            g.setIsEnabled(enabled ? 1 : 0);
            groupMapper.updateById(g);
        }

        moduleMapper.update(null, new LambdaUpdateWrapper<SysModule>()
                .eq(SysModule::getIndustryCode, code)
                .set(SysModule::getIsVisible, enabled ? 1 : 0));

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", code);
        r.put("name", ind.getName());
        r.put("enabled", enabled);
        return r;
    }
}
