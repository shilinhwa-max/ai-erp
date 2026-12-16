package com.aierp.module.system;

import com.aierp.common.exception.BizException;
import com.aierp.module.system.entity.SysIndustry;
import com.aierp.module.system.entity.SysModule;
import com.aierp.module.system.entity.SysModuleGroup;
import com.aierp.module.system.mapper.SysIndustryMapper;
import com.aierp.module.system.mapper.SysModuleGroupMapper;
import com.aierp.module.system.mapper.SysModuleMapper;
import com.aierp.module.system.service.IndustryService;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 行业方案：列表构建 / 启用停用联动（行业开关 → 分组启用 → 模块导航可见）。
 */
class IndustryServiceTest {

    private SysIndustryMapper industryMapper;
    private SysModuleGroupMapper groupMapper;
    private SysModuleMapper moduleMapper;
    private IndustryService service;

    @BeforeEach
    void setUp() {
        // 单测不依赖 Spring 上下文：手动预热 lambda 缓存（Wrapper 需要 TableInfo）
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysModule.class);
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysIndustry.class);
        industryMapper = Mockito.mock(SysIndustryMapper.class);
        groupMapper = Mockito.mock(SysModuleGroupMapper.class);
        moduleMapper = Mockito.mock(SysModuleMapper.class);
        service = new IndustryService(industryMapper, groupMapper, moduleMapper);
    }

    private SysIndustry industry(Long id, String code, String name, int enabled, int sort) {
        SysIndustry ind = new SysIndustry();
        ind.setId(id);
        ind.setIndustryCode(code);
        ind.setName(name);
        ind.setCategory("制造业");
        ind.setIcon("factory");
        ind.setDescription("desc-" + code);
        ind.setSortNo(sort);
        ind.setIsEnabled(enabled);
        return ind;
    }

    private SysModule indModule(Long id, String code, String industryCode, String name, int visible) {
        SysModule m = new SysModule();
        m.setId(id);
        m.setModuleCode(code);
        m.setGroupCode("ind-" + industryCode);
        m.setIndustryCode(industryCode);
        m.setName(name);
        m.setKind("opt");
        m.setIsStd(0);
        m.setIsCustom(0);
        m.setTemplate("doc");
        m.setSortNo(1);
        m.setIsEnabled(1);
        m.setIsVisible(visible);
        return m;
    }

    @Test
    @SuppressWarnings("unchecked")
    void listBuildsIndustriesWithModulesAndEnabledCount() {
        when(industryMapper.selectList(any())).thenReturn(List.of(
                industry(1L, "machinery", "机械装备", 1, 1),
                industry(2L, "electronics", "电子电器", 0, 2)));
        when(moduleMapper.selectList(any())).thenReturn(List.of(
                indModule(1L, "ind-machinery-project", "machinery", "项目型订单", 1),
                indModule(2L, "ind-machinery-casting", "machinery", "铸锻件管理", 1),
                indModule(3L, "ind-electronics-smt", "electronics", "SMT 贴片工单", 0)));

        Map<String, Object> root = service.list();

        assertEquals(2, root.get("total"));
        assertEquals(1, root.get("enabledCount"));
        List<Map<String, Object>> inds = (List<Map<String, Object>>) root.get("industries");
        Map<String, Object> machinery = inds.get(0);
        assertEquals("machinery", machinery.get("code"));
        assertEquals(true, machinery.get("enabled"));
        assertEquals("ind-machinery", machinery.get("groupCode"));
        assertEquals(2, ((List<?>) machinery.get("modules")).size());
        Map<String, Object> electronics = inds.get(1);
        assertEquals(false, electronics.get("enabled"));
        assertEquals(1, ((List<?>) electronics.get("modules")).size());
    }

    @Test
    void enableFlipsIndustryGroupAndModuleVisibility() {
        when(industryMapper.selectOne(any())).thenReturn(industry(1L, "machinery", "机械装备", 0, 1));
        SysModuleGroup g = new SysModuleGroup();
        g.setId(1L);
        g.setGroupCode("ind-machinery");
        g.setName("机械装备");
        g.setIsEnabled(0);
        when(groupMapper.selectOne(any())).thenReturn(g);

        Map<String, Object> r = service.enable("machinery", true);

        ArgumentCaptor<SysIndustry> indCap = ArgumentCaptor.forClass(SysIndustry.class);
        verify(industryMapper).updateById(indCap.capture());
        assertEquals(1, indCap.getValue().getIsEnabled());

        ArgumentCaptor<SysModuleGroup> gCap = ArgumentCaptor.forClass(SysModuleGroup.class);
        verify(groupMapper).updateById(gCap.capture());
        assertEquals(1, gCap.getValue().getIsEnabled());

        verify(moduleMapper).update(isNull(), any());

        assertEquals("machinery", r.get("code"));
        assertEquals("机械装备", r.get("name"));
        assertEquals(true, r.get("enabled"));
    }

    @Test
    void enableRejectsUnknownIndustry() {
        when(industryMapper.selectOne(any())).thenReturn(null);
        BizException e = assertThrows(BizException.class, () -> service.enable("nope", true));
        assertEquals(404, e.getCode());
    }
}
