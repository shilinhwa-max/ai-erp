package com.aierp.module.system;

import com.aierp.common.exception.BizException;
import com.aierp.module.system.dto.ModuleCreateReq;
import com.aierp.module.system.dto.ModuleSettingsReq;
import com.aierp.module.system.entity.SysIndustry;
import com.aierp.module.system.entity.SysModule;
import com.aierp.module.system.entity.SysModuleGroup;
import com.aierp.module.system.mapper.SysIndustryMapper;
import com.aierp.module.system.mapper.SysModuleGroupMapper;
import com.aierp.module.system.mapper.SysModuleMapper;
import com.aierp.module.system.service.ModuleRegistryService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 模块注册表：树构建（自定义名/流程解析）/ 改名校验 / 重置 / 显隐切换 / 自定义模块增删。
 */
class ModuleRegistryServiceTest {

    private SysModuleGroupMapper groupMapper;
    private SysModuleMapper moduleMapper;
    private SysIndustryMapper industryMapper;
    private ModuleRegistryService service;

    @BeforeEach
    void setUp() {
        // 单测不依赖 Spring 上下文：手动预热 lambda 缓存（LambdaUpdateWrapper.set 需要 TableInfo）
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysModule.class);
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysIndustry.class);
        groupMapper = Mockito.mock(SysModuleGroupMapper.class);
        moduleMapper = Mockito.mock(SysModuleMapper.class);
        industryMapper = Mockito.mock(SysIndustryMapper.class);
        service = new ModuleRegistryService(groupMapper, moduleMapper, industryMapper);
    }

    private SysModuleGroup group(Long id, String code, String name, String custom, int sort) {
        SysModuleGroup g = new SysModuleGroup();
        g.setId(id);
        g.setGroupCode(code);
        g.setName(name);
        g.setCustomName(custom);
        g.setIcon("users");
        g.setSortNo(sort);
        g.setIsSolo(0);
        g.setIsEnabled(1);
        return g;
    }

    private SysModule module(Long id, String code, String groupCode, String name, String custom,
                             String kind, int isStd, String template, String flowJson, int sort) {
        SysModule m = new SysModule();
        m.setId(id);
        m.setModuleCode(code);
        m.setGroupCode(groupCode);
        m.setName(name);
        m.setCustomName(custom);
        m.setKind(kind);
        m.setIsStd(isStd);
        m.setIsCustom(0);
        m.setTemplate(template);
        m.setDescription("desc-" + code);
        m.setFlowJson(flowJson);
        m.setSortNo(sort);
        m.setIsEnabled(1);
        m.setIsVisible(1);
        return m;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> treeOf(SysModuleGroup g) {
        when(groupMapper.selectList(any())).thenReturn(List.of(g));
        when(moduleMapper.selectList(any())).thenReturn(groupModulesFor(g.getGroupCode()));
        return service.tree();
    }

    private List<SysModule> groupModulesFor(String groupCode) {
        return List.of(
                module(1L, "hr", groupCode, "人事管理", "员工中心", "own", 1, "bespoke",
                        "[\"入职\",\"调岗\"]", 1),
                module(2L, "payroll", groupCode, "薪资管理", null, "own", 1, "doc", null, 2));
    }

    @Test
    void treeBuildsGroupsInDbOrderWithCustomNamesAndFlow() {
        SysModuleGroup hr = group(1L, "hr", "人力资源", "人事部", 3);
        Map<String, Object> root = treeOf(hr);

        assertEquals(2, root.get("totalModules"));
        List<Map<String, Object>> groups = (List<Map<String, Object>>) root.get("groups");
        assertEquals(1, groups.size());

        Map<String, Object> g = groups.get(0);
        assertEquals("hr", g.get("code"));
        assertEquals("人事部", g.get("displayName"));
        assertTrue((Boolean) g.get("enabled"));

        List<Map<String, Object>> items = (List<Map<String, Object>>) g.get("modules");
        assertEquals(2, items.size());

        Map<String, Object> first = items.get(0);
        assertEquals("hr", first.get("code"));
        assertEquals("员工中心", first.get("displayName"));
        assertTrue((Boolean) first.get("customized"));
        assertEquals(List.of("入职", "调岗"), first.get("flow"));
        assertEquals(Boolean.TRUE, first.get("std"));

        Map<String, Object> second = items.get(1);
        assertEquals("薪资管理", second.get("displayName"));
        assertFalse((Boolean) second.get("customized"));
        assertEquals(List.of(), second.get("flow"));
    }

    @Test
    void treeToleratesBrokenFlowJson() {
        SysModuleGroup g = group(1L, "hr", "人力资源", null, 1);
        when(groupMapper.selectList(any())).thenReturn(List.of(g));
        when(moduleMapper.selectList(any())).thenReturn(List.of(
                module(1L, "hr", "hr", "人事管理", null, "own", 1, "bespoke", "{broken", 1)));

        Map<String, Object> root = service.tree();
        List<Map<String, Object>> items =
                (List<Map<String, Object>>) ((List<Map<String, Object>>) root.get("groups")).get(0).get("modules");
        assertEquals(List.of(), items.get(0).get("flow"));
    }

    @Test
    void renameTrimsAndPersists() {
        SysModule m = module(1L, "hr", "hr", "人事管理", null, "own", 1, "bespoke", null, 1);
        when(moduleMapper.selectOne(any())).thenReturn(m);

        Map<String, Object> r = service.rename("hr", "  员工中心  ");

        ArgumentCaptor<SysModule> cap = ArgumentCaptor.forClass(SysModule.class);
        verify(moduleMapper).updateById(cap.capture());
        assertEquals("员工中心", cap.getValue().getCustomName());
        assertEquals("员工中心", r.get("name"));
        assertEquals("hr", r.get("code"));
    }

    @Test
    void renameRejectsBlankAndTooLongAndUnknown() {
        BizException blank = assertThrows(BizException.class, () -> service.rename("hr", "   "));
        assertEquals(400, blank.getCode());

        BizException tooLong = assertThrows(BizException.class,
                () -> service.rename("hr", "很长很长很长很长很长很长很长很长很长很长名字"));
        assertEquals(400, tooLong.getCode());

        when(moduleMapper.selectOne(any())).thenReturn(null);
        BizException unknown = assertThrows(BizException.class, () -> service.rename("nope", "新名"));
        assertEquals(404, unknown.getCode());
    }

    @Test
    void resetNameClearsCustomName() {
        SysModule m = module(1L, "hr", "hr", "人事管理", "员工中心", "own", 1, "bespoke", null, 1);
        when(moduleMapper.selectOne(any())).thenReturn(m);

        Map<String, Object> r = service.resetName("hr");

        verify(moduleMapper).update(any(), any());
        assertEquals("人事管理", r.get("name"));
        assertEquals("hr", r.get("code"));
    }

    @Test
    void renameGroupTrimsAndPersistsAndRejectsUnknown() {
        SysModuleGroup g = group(1L, "hr", "人力资源", null, 1);
        when(groupMapper.selectOne(any())).thenReturn(g);

        Map<String, Object> r = service.renameGroup("hr", " 人事部 ");
        ArgumentCaptor<SysModuleGroup> cap = ArgumentCaptor.forClass(SysModuleGroup.class);
        verify(groupMapper).updateById(cap.capture());
        assertEquals("人事部", cap.getValue().getCustomName());
        assertEquals("人事部", r.get("name"));

        when(groupMapper.selectOne(any())).thenReturn(null);
        BizException e = assertThrows(BizException.class, () -> service.renameGroup("nope", "x"));
        assertEquals(404, e.getCode());
    }

    @Test
    void updateSettingsTogglesVisibleAndEnabled() {
        SysModule m = module(1L, "hr", "hr", "人事管理", null, "own", 1, "bespoke", null, 1);
        when(moduleMapper.selectOne(any())).thenReturn(m);

        ModuleSettingsReq req = new ModuleSettingsReq();
        req.setVisible(false);
        Map<String, Object> r = service.updateSettings("hr", req);

        ArgumentCaptor<SysModule> cap = ArgumentCaptor.forClass(SysModule.class);
        verify(moduleMapper).updateById(cap.capture());
        assertEquals(0, cap.getValue().getIsVisible());
        assertEquals(1, cap.getValue().getIsEnabled());
        assertEquals(false, r.get("visible"));
        assertEquals(true, r.get("enabled"));

        ModuleSettingsReq empty = new ModuleSettingsReq();
        BizException e = assertThrows(BizException.class, () -> service.updateSettings("hr", empty));
        assertEquals(400, e.getCode());

        when(moduleMapper.selectOne(any())).thenReturn(null);
        ModuleSettingsReq req2 = new ModuleSettingsReq();
        req2.setEnabled(true);
        BizException notFound = assertThrows(BizException.class, () -> service.updateSettings("nope", req2));
        assertEquals(404, notFound.getCode());
    }

    @Test
    void createCustomInsertsModuleWithGeneratedCode() {
        when(groupMapper.selectOne(any())).thenReturn(group(1L, "platform", "平台管理", null, 15));
        when(moduleMapper.selectCount(any())).thenReturn(2L);
        when(moduleMapper.selectOne(any())).thenReturn(null);
        when(moduleMapper.selectList(any())).thenReturn(List.of());

        ModuleCreateReq req = new ModuleCreateReq();
        req.setName("  项目管理  ");
        req.setGroupCode("platform");
        req.setDescription("自定义项目管理模块");

        Map<String, Object> r = service.createCustom(req);

        ArgumentCaptor<SysModule> cap = ArgumentCaptor.forClass(SysModule.class);
        verify(moduleMapper).insert(cap.capture());
        SysModule saved = cap.getValue();
        assertEquals("cm-0003", saved.getModuleCode());
        assertEquals("项目管理", saved.getName());
        assertEquals("platform", saved.getGroupCode());
        assertEquals("doc", saved.getTemplate());
        assertEquals("own", saved.getKind());
        assertEquals(0, saved.getIsStd());
        assertEquals(1, saved.getIsCustom());
        assertEquals(1, saved.getIsVisible());
        assertEquals(1, saved.getIsEnabled());
        assertNull(saved.getIndustryCode());
        assertEquals("cm-0003", r.get("code"));
        assertEquals("项目管理", r.get("name"));
    }

    @Test
    void createCustomValidatesGroupIndustryAndName() {
        when(groupMapper.selectOne(any())).thenReturn(null);
        ModuleCreateReq badGroup = new ModuleCreateReq();
        badGroup.setName("模块A");
        badGroup.setGroupCode("nope");
        assertEquals(400, assertThrows(BizException.class, () -> service.createCustom(badGroup)).getCode());

        when(groupMapper.selectOne(any())).thenReturn(group(1L, "platform", "平台管理", null, 15));
        when(groupMapper.selectOne(any())).thenReturn(group(1L, "platform", "平台管理", null, 15));
        when(industryMapper.selectCount(any())).thenReturn(0L);
        ModuleCreateReq badIndustry = new ModuleCreateReq();
        badIndustry.setName("模块A");
        badIndustry.setGroupCode("platform");
        badIndustry.setIndustryCode("nope");
        assertEquals(400, assertThrows(BizException.class, () -> service.createCustom(badIndustry)).getCode());

        ModuleCreateReq blankName = new ModuleCreateReq();
        blankName.setName("   ");
        blankName.setGroupCode("platform");
        assertEquals(400, assertThrows(BizException.class, () -> service.createCustom(blankName)).getCode());
    }

    @Test
    void deleteCustomRejectsBuiltinAndRemovesCustom() {
        when(moduleMapper.selectOne(any())).thenReturn(
                module(9L, "hr", "hr", "人事管理", null, "own", 1, "bespoke", null, 1));
        assertEquals(400, assertThrows(BizException.class, () -> service.deleteCustom("hr")).getCode());

        SysModule custom = module(10L, "cm-0001", "platform", "项目管理", null, "own", 0, "doc", null, 10);
        custom.setIsCustom(1);
        when(moduleMapper.selectOne(any())).thenReturn(custom);
        Map<String, Object> r = service.deleteCustom("cm-0001");
        verify(moduleMapper).deleteById(10L);
        assertEquals("cm-0001", r.get("code"));

        when(moduleMapper.selectOne(any())).thenReturn(null);
        assertEquals(404, assertThrows(BizException.class, () -> service.deleteCustom("nope")).getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void customModulesListsWithGroupAndIndustryNames() {
        SysModule custom = module(10L, "cm-0001", "platform", "项目管理", null, "own", 0, "doc", null, 10);
        custom.setIsCustom(1);
        custom.setIndustryCode("machinery");
        when(moduleMapper.selectList(any())).thenReturn(List.of(custom));
        SysModuleGroup g = group(1L, "platform", "平台管理", null, 15);
        when(groupMapper.selectList(any())).thenReturn(List.of(g));
        SysIndustry ind = new SysIndustry();
        ind.setIndustryCode("machinery");
        ind.setName("机械装备");
        when(industryMapper.selectList(any())).thenReturn(List.of(ind));

        List<Map<String, Object>> rows = service.customModules();
        assertEquals(1, rows.size());
        assertEquals("平台管理", rows.get(0).get("groupName"));
        assertEquals("机械装备", rows.get(0).get("industryName"));
    }
}
