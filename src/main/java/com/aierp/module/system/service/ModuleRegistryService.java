package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.system.dto.ModuleCreateReq;
import com.aierp.module.system.dto.ModuleSettingsReq;
import com.aierp.module.system.entity.SysIndustry;
import com.aierp.module.system.entity.SysModule;
import com.aierp.module.system.entity.SysModuleGroup;
import com.aierp.module.system.mapper.SysIndustryMapper;
import com.aierp.module.system.mapper.SysModuleGroupMapper;
import com.aierp.module.system.mapper.SysModuleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 模块注册表：框架全量菜单树 + 名称用户自定义（模块与分组均可改名）+ 自定义模块管理。
 */
@Service
public class ModuleRegistryService {

    private static final int MAX_NAME_LEN = 20;
    private static final String CUSTOM_PREFIX = "cm-";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final SysModuleGroupMapper groupMapper;
    private final SysModuleMapper moduleMapper;
    private final SysIndustryMapper industryMapper;

    public ModuleRegistryService(SysModuleGroupMapper groupMapper, SysModuleMapper moduleMapper,
                                 SysIndustryMapper industryMapper) {
        this.groupMapper = groupMapper;
        this.moduleMapper = moduleMapper;
        this.industryMapper = industryMapper;
    }

    /** 全量模块树（分组按 sort_no、模块按 sort_no），custom_name 非空时优先展示 */
    public Map<String, Object> tree() {
        List<SysModuleGroup> groups = groupMapper.selectList(
                new LambdaQueryWrapper<SysModuleGroup>().orderByAsc(SysModuleGroup::getSortNo));
        List<SysModule> modules = moduleMapper.selectList(
                new LambdaQueryWrapper<SysModule>().orderByAsc(SysModule::getSortNo));

        List<Map<String, Object>> outGroups = new ArrayList<>();
        for (SysModuleGroup g : groups) {
            Map<String, Object> gm = new LinkedHashMap<>();
            gm.put("code", g.getGroupCode());
            gm.put("name", g.getName());
            gm.put("displayName", display(g.getCustomName(), g.getName()));
            gm.put("icon", g.getIcon());
            gm.put("industry", g.getIndustryCode());
            gm.put("solo", g.getIsSolo() != null && g.getIsSolo() == 1);
            gm.put("enabled", g.getIsEnabled() == null || g.getIsEnabled() == 1);

            List<Map<String, Object>> items = new ArrayList<>();
            for (SysModule m : modules) {
                if (!g.getGroupCode().equals(m.getGroupCode())) {
                    continue;
                }
                Map<String, Object> mm = new LinkedHashMap<>();
                mm.put("code", m.getModuleCode());
                mm.put("name", m.getName());
                mm.put("displayName", display(m.getCustomName(), m.getName()));
                mm.put("customized", m.getCustomName() != null && !m.getCustomName().isBlank());
                mm.put("kind", m.getKind());
                mm.put("std", m.getIsStd() != null && m.getIsStd() == 1);
                mm.put("isCustom", m.getIsCustom() != null && m.getIsCustom() == 1);
                mm.put("industryCode", m.getIndustryCode());
                mm.put("template", m.getTemplate());
                mm.put("description", m.getDescription());
                mm.put("flow", parseFlow(m.getFlowJson()));
                mm.put("enabled", m.getIsEnabled() == null || m.getIsEnabled() == 1);
                mm.put("visible", m.getIsVisible() == null || m.getIsVisible() == 1);
                items.add(mm);
            }
            gm.put("modules", items);
            outGroups.add(gm);
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("groups", outGroups);
        root.put("totalModules", modules.size());
        return root;
    }

    public Map<String, Object> rename(String moduleCode, String name) {
        String trimmed = normalizeName(name);
        SysModule m = findModule(moduleCode);
        m.setCustomName(trimmed);
        moduleMapper.updateById(m);
        return result(m.getModuleCode(), trimmed);
    }

    public Map<String, Object> resetName(String moduleCode) {
        SysModule m = findModule(moduleCode);
        // updateById 默认忽略 null 字段，须用 UpdateWrapper 显式置 NULL 清空自定义名
        moduleMapper.update(null, new LambdaUpdateWrapper<SysModule>()
                .eq(SysModule::getModuleCode, m.getModuleCode())
                .set(SysModule::getCustomName, null));
        return result(m.getModuleCode(), m.getName());
    }

    public Map<String, Object> renameGroup(String groupCode, String name) {
        String trimmed = normalizeName(name);
        SysModuleGroup g = groupMapper.selectOne(
                new LambdaQueryWrapper<SysModuleGroup>().eq(SysModuleGroup::getGroupCode, groupCode));
        if (g == null) {
            throw new BizException(404, "分组不存在");
        }
        g.setCustomName(trimmed);
        groupMapper.updateById(g);
        return result(g.getGroupCode(), trimmed);
    }

    public Map<String, Object> updateSettings(String moduleCode, ModuleSettingsReq req) {
        if (req.getVisible() == null && req.getEnabled() == null) {
            throw new BizException(400, "无可更新字段");
        }
        SysModule m = findModule(moduleCode);
        if (req.getVisible() != null) {
            m.setIsVisible(Boolean.TRUE.equals(req.getVisible()) ? 1 : 0);
        }
        if (req.getEnabled() != null) {
            m.setIsEnabled(Boolean.TRUE.equals(req.getEnabled()) ? 1 : 0);
        }
        moduleMapper.updateById(m);
        Map<String, Object> r = result(m.getModuleCode(), display(m.getCustomName(), m.getName()));
        r.put("visible", m.getIsVisible() == 1);
        r.put("enabled", m.getIsEnabled() == 1);
        return r;
    }

    private SysModule findModule(String code) {
        SysModule m = moduleMapper.selectOne(
                new LambdaQueryWrapper<SysModule>().eq(SysModule::getModuleCode, code));
        if (m == null) {
            throw new BizException(404, "模块不存在");
        }
        return m;
    }

    /** 自定义模块列表（is_custom=1），含分组名与行业名 */
    public List<Map<String, Object>> customModules() {
        List<SysModule> rows = moduleMapper.selectList(new LambdaQueryWrapper<SysModule>()
                .eq(SysModule::getIsCustom, 1)
                .orderByDesc(SysModule::getId));
        if (rows == null) {
            rows = List.of();
        }
        Map<String, String> groupNames = new HashMap<>();
        List<SysModuleGroup> groups = groupMapper.selectList(new LambdaQueryWrapper<>());
        if (groups != null) {
            for (SysModuleGroup g : groups) {
                groupNames.put(g.getGroupCode(), display(g.getCustomName(), g.getName()));
            }
        }
        Map<String, String> industryNames = new HashMap<>();
        List<SysIndustry> industries = industryMapper.selectList(new LambdaQueryWrapper<>());
        if (industries != null) {
            for (SysIndustry i : industries) {
                industryNames.put(i.getIndustryCode(), i.getName());
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysModule m : rows) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("code", m.getModuleCode());
            r.put("name", display(m.getCustomName(), m.getName()));
            r.put("groupCode", m.getGroupCode());
            r.put("groupName", groupNames.getOrDefault(m.getGroupCode(), m.getGroupCode()));
            r.put("industryCode", m.getIndustryCode());
            r.put("industryName", m.getIndustryCode() == null ? null : industryNames.get(m.getIndustryCode()));
            r.put("template", m.getTemplate());
            r.put("description", m.getDescription());
            r.put("visible", m.getIsVisible() != null && m.getIsVisible() == 1);
            out.add(r);
        }
        return out;
    }

    /** 新建自定义模块：挂到指定分组（可关联行业），编码自动生成 cm-XXXX */
    public Map<String, Object> createCustom(ModuleCreateReq req) {
        String name = normalizeName(req.getName());
        String groupCode = req.getGroupCode() == null ? "" : req.getGroupCode().trim();
        SysModuleGroup g = groupMapper.selectOne(
                new LambdaQueryWrapper<SysModuleGroup>().eq(SysModuleGroup::getGroupCode, groupCode));
        if (g == null) {
            throw new BizException(400, "分组不存在");
        }
        String industryCode = req.getIndustryCode();
        if (industryCode != null && !industryCode.isBlank()) {
            Long cnt = industryMapper.selectCount(
                    new LambdaQueryWrapper<SysIndustry>().eq(SysIndustry::getIndustryCode, industryCode));
            if (cnt == null || cnt == 0) {
                throw new BizException(400, "行业不存在");
            }
        } else {
            industryCode = null;
        }
        String code = nextCustomCode();
        SysModule m = new SysModule();
        m.setModuleCode(code);
        m.setGroupCode(groupCode);
        m.setIndustryCode(industryCode);
        m.setName(name);
        m.setKind("own");
        m.setIsStd(0);
        m.setIsCustom(1);
        String template = req.getTemplate() == null ? "" : req.getTemplate().trim();
        m.setTemplate(template.isEmpty() ? "doc" : template);
        String desc = req.getDescription() == null ? null : req.getDescription().trim();
        m.setDescription(desc == null || desc.isEmpty() ? null : desc);
        m.setSortNo(nextSortNo(groupCode));
        m.setIsEnabled(1);
        m.setIsVisible(1);
        moduleMapper.insert(m);
        Map<String, Object> r = result(code, name);
        r.put("groupCode", groupCode);
        r.put("industryCode", industryCode);
        return r;
    }

    /** 删除自定义模块（内置模块不可删除） */
    public Map<String, Object> deleteCustom(String code) {
        SysModule m = findModule(code);
        if (m.getIsCustom() == null || m.getIsCustom() != 1) {
            throw new BizException(400, "内置模块不可删除（可改名或从导航隐藏）");
        }
        moduleMapper.deleteById(m.getId());
        return result(code, display(m.getCustomName(), m.getName()));
    }

    private String nextCustomCode() {
        Long count = moduleMapper.selectCount(
                new LambdaQueryWrapper<SysModule>().likeRight(SysModule::getModuleCode, CUSTOM_PREFIX));
        long seq = (count == null ? 0 : count) + 1;
        String code = String.format("%s%04d", CUSTOM_PREFIX, seq);
        while (moduleMapper.selectOne(new LambdaQueryWrapper<SysModule>()
                .eq(SysModule::getModuleCode, code)) != null) {
            seq++;
            code = String.format("%s%04d", CUSTOM_PREFIX, seq);
        }
        return code;
    }

    private int nextSortNo(String groupCode) {
        List<SysModule> siblings = moduleMapper.selectList(
                new LambdaQueryWrapper<SysModule>().eq(SysModule::getGroupCode, groupCode));
        if (siblings == null || siblings.isEmpty()) {
            return 1;
        }
        int max = 0;
        for (SysModule s : siblings) {
            if (s.getSortNo() != null && s.getSortNo() > max) {
                max = s.getSortNo();
            }
        }
        return max + 1;
    }

    private String normalizeName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new BizException(400, "名称不能为空");
        }
        if (trimmed.length() > MAX_NAME_LEN) {
            throw new BizException(400, "名称最长 " + MAX_NAME_LEN + " 个字");
        }
        return trimmed;
    }

    private static String display(String custom, String fallback) {
        return custom == null || custom.isBlank() ? fallback : custom;
    }

    private List<String> parseFlow(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return JSON.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    private Map<String, Object> result(String code, String name) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", code);
        r.put("name", name);
        return r;
    }
}
