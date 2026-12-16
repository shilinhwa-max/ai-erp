package com.aierp.module.system;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.AuthUser;
import com.aierp.common.security.PermissionService;
import com.aierp.common.view.ColumnMeta;
import com.aierp.common.view.TableColumnRegistry;
import com.aierp.module.system.dto.ViewConfig;
import com.aierp.module.system.entity.SysViewPref;
import com.aierp.module.system.mapper.SysViewPrefMapper;
import com.aierp.module.system.service.CustomFieldService;
import com.aierp.module.system.service.ViewPrefService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户视角 P0：表格视图偏好 —— 默认回退、合并、校验、权限过滤、归属校验。
 */
class ViewPrefServiceTest {

    private static final ObjectMapper M = new ObjectMapper();

    private SysViewPrefMapper mapper;
    private PermissionService permissionService;
    private TableColumnRegistry registry;
    private CustomFieldService customFieldService;
    private ViewPrefService service;

    @BeforeEach
    void setUp() {
        // 无 Spring 容器时初始化 MyBatis-Plus 实体元数据（LambdaUpdateWrapper.set 需要列缓存）
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                SysViewPref.class);
        mapper = Mockito.mock(SysViewPrefMapper.class);
        permissionService = Mockito.mock(PermissionService.class);
        when(permissionService.check(any())).thenReturn(true);
        registry = new TableColumnRegistry();
        customFieldService = Mockito.mock(CustomFieldService.class);
        service = new ViewPrefService(mapper, registry, permissionService, customFieldService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AuthUser(7L, "tester", List.of()), null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private JsonNode json(String s) {
        try {
            return M.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private SysViewPref row(Long id, String tableKey, String name, boolean isDefault, String configJson) {
        SysViewPref r = new SysViewPref();
        r.setId(id);
        r.setUserId(7L);
        r.setTableKey(tableKey);
        r.setName(name);
        r.setIsDefault(isDefault ? 1 : 0);
        r.setConfigJson(configJson);
        return r;
    }

    @Test
    void resolveFallsBackToRegistryDefaultWhenNoViews() {
        when(mapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> out = service.resolve("sale_order");

        assertEquals("sale_order", out.get("tableKey"));
        List<?> columns = (List<?>) out.get("columns");
        assertEquals(registry.columnsOf("sale_order").size(), columns.size());
        Map<?, ?> resolved = (Map<?, ?>) out.get("resolved");
        assertEquals("default", resolved.get("source"));
        ViewConfig cfg = (ViewConfig) resolved.get("config");
        // 默认可见列：docNo/orderDate/customerId/totalAmount/status
        long visible = cfg.getColumns().stream().filter(c -> Boolean.TRUE.equals(c.getVisible())).count();
        assertEquals(5, visible);
        assertEquals(10, cfg.getPageSize());
        assertEquals("comfortable", cfg.getDensity());
    }

    @Test
    void resolveMergesStoredConfigDropsUnknownAndAppendsMissing() {
        String stored = """
                {"version":1,"density":"compact","pageSize":50,
                 "columns":[
                   {"key":"nope","visible":true},
                   {"key":"totalAmount","visible":false,"width":9999},
                   {"key":"docNo","visible":false,"width":180}
                 ]}""";
        when(mapper.selectList(any())).thenReturn(List.of(
                row(1L, "sale_order", "默认视图", true, stored)));

        Map<String, Object> out = service.resolve("sale_order");
        Map<?, ?> resolved = (Map<?, ?>) out.get("resolved");
        assertEquals("user", resolved.get("source"));
        ViewConfig cfg = (ViewConfig) resolved.get("config");

        // 未知列被丢弃；宽度收敛到上限；补齐注册表其余列
        assertEquals(registry.columnsOf("sale_order").size(), cfg.getColumns().size());
        // 保留存库顺序：totalAmount 在前（nope 被丢弃），docNo 随后
        assertEquals("totalAmount", cfg.getColumns().get(0).getKey());
        assertTrue(cfg.getColumns().stream().noneMatch(c -> "nope".equals(c.getKey())));
        // totalAmount 宽度 9999 → 收敛 800，可见性保持存库值 false
        assertEquals(800, cfg.getColumns().get(0).getWidth());
        assertFalse(cfg.getColumns().get(0).getVisible());
        var docNo = cfg.getColumns().stream().filter(c -> "docNo".equals(c.getKey())).findFirst().orElseThrow();
        assertEquals(180, docNo.getWidth());
        assertFalse(docNo.getVisible());
        // 补齐的 orderDate 按注册表默认可见
        var orderDate = cfg.getColumns().stream().filter(c -> "orderDate".equals(c.getKey())).findFirst().orElseThrow();
        assertTrue(orderDate.getVisible());
        assertEquals("compact", cfg.getDensity());
        assertEquals(50, cfg.getPageSize());
    }

    @Test
    void saveDefaultRejectsUnknownColumnAndKeepsAtLeastOneVisible() {
        BizException e1 = assertThrows(BizException.class, () -> service.saveDefault("sale_order",
                json("{\"columns\":[{\"key\":\"hack\"}]}")));
        assertEquals(400, e1.getCode());

        BizException e2 = assertThrows(BizException.class, () -> service.saveDefault("sale_order",
                json("{\"columns\":[{\"key\":\"docNo\",\"visible\":false},{\"key\":\"status\",\"visible\":false}]}")));
        assertEquals(400, e2.getCode());
    }

    @Test
    void saveDefaultInsertsNormalizedRowWhenAbsent() {
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> out = service.saveDefault("purchase_order",
                json("{\"density\":\"compact\",\"pageSize\":20,\"columns\":[{\"key\":\"docNo\",\"visible\":true,\"width\":9999}]}"));

        ArgumentCaptor<SysViewPref> captor = ArgumentCaptor.forClass(SysViewPref.class);
        verify(mapper).insert(captor.capture());
        SysViewPref saved = captor.getValue();
        assertEquals(ViewPrefService.DEFAULT_VIEW_NAME, saved.getName());
        assertEquals(1, saved.getIsDefault());
        assertEquals(7L, saved.getUserId());
        assertTrue(saved.getConfigJson().contains("\"width\":800"));
        assertNotNull(out.get("columns"));
        verify(mapper).update(isNull(), any());
    }

    @Test
    void createViewRejectsReservedAndDuplicateNames() {
        BizException reserved = assertThrows(BizException.class, () -> service.createView("sale_order",
                "默认视图", json("{\"columns\":[{\"key\":\"docNo\"}]}")));
        assertEquals(400, reserved.getCode());

        when(mapper.selectOne(any())).thenReturn(row(9L, "sale_order", "催款视图", false, "{}"));
        BizException dup = assertThrows(BizException.class, () -> service.createView("sale_order",
                "催款视图", json("{\"columns\":[{\"key\":\"docNo\"}]}")));
        assertEquals(409, dup.getCode());
    }

    @Test
    void writeOperationsRejectForeignViews() {
        SysViewPref foreign = row(5L, "sale_order", "别人的视图", false, "{}");
        foreign.setUserId(99L);
        when(mapper.selectById(5L)).thenReturn(foreign);

        assertEquals(404, assertThrows(BizException.class, () -> service.setDefault(5L)).getCode());
        assertEquals(404, assertThrows(BizException.class, () -> service.deleteView(5L)).getCode());
        assertEquals(404, assertThrows(BizException.class,
                () -> service.updateView(5L, "改名", json("{\"columns\":[{\"key\":\"docNo\"}]}"))).getCode());
    }

    @Test
    void resolveFiltersColumnsByPermission() {
        TableColumnRegistry guarded = Mockito.mock(TableColumnRegistry.class);
        when(guarded.columnsOf("fin_x")).thenReturn(List.of(
                new ColumnMeta("amount", "金额", "money", 130, "right", true, null),
                new ColumnMeta("cost", "成本", "money", 130, "right", false, "finance:approve")));
        when(permissionService.check("finance:approve")).thenReturn(false);
        ViewPrefService guardedService = new ViewPrefService(mapper, guarded, permissionService, customFieldService);
        when(mapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> out = guardedService.resolve("fin_x");

        List<?> columns = (List<?>) out.get("columns");
        assertEquals(1, columns.size());
        assertEquals("amount", ((Map<?, ?>) columns.get(0)).get("key"));
        ViewConfig cfg = (ViewConfig) ((Map<?, ?>) out.get("resolved")).get("config");
        assertEquals(1, cfg.getColumns().size());
    }

    @Test
    void mergeForcesAtLeastOneVisibleWhenNothingVisible() {
        TableColumnRegistry single = Mockito.mock(TableColumnRegistry.class);
        when(single.columnsOf("t")).thenReturn(List.of(
                new ColumnMeta("only", "仅列", "text", 100, "left", false, null)));
        ViewPrefService singleService = new ViewPrefService(mapper, single, permissionService, customFieldService);
        when(mapper.selectList(any())).thenReturn(List.of(
                row(2L, "t", "默认视图", true, "{\"columns\":[{\"key\":\"only\",\"visible\":false}]}")));

        Map<String, Object> out = singleService.resolve("t");
        ViewConfig cfg = (ViewConfig) ((Map<?, ?>) out.get("resolved")).get("config");
        assertEquals(1, cfg.getColumns().size());
        assertTrue(cfg.getColumns().get(0).getVisible());
    }

    @Test
    void deleteActiveViewPromotesSavedDefaultView() {
        SysViewPref active = row(3L, "sale_order", "大额订单", true, "{}");
        when(mapper.selectById(3L)).thenReturn(active);
        SysViewPref savedDefault = row(2L, "sale_order", ViewPrefService.DEFAULT_VIEW_NAME, false, "{}");
        when(mapper.selectOne(any())).thenReturn(savedDefault);
        when(mapper.selectList(any())).thenReturn(List.of());
        service.deleteView(3L);
        // 删除生效视图后，个人「默认视图」应被重新激活
        assertEquals(1, savedDefault.getIsDefault());
        verify(mapper).updateById(savedDefault);
    }

    @Test
    void unknownTableRejected() {
        assertEquals(404, assertThrows(BizException.class, () -> service.resolve("no_such_table")).getCode());
    }

    @Test
    void customColumnsParticipateInResolveAndSave() {
        when(customFieldService.columnMeta("sale_order")).thenReturn(List.of(
                new ColumnMeta("ext.cf_ab12cd34", "项目号", "text", 120, "left", false, null)));
        when(mapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> out = service.resolve("sale_order");
        assertEquals(registry.columnsOf("sale_order").size() + 1, ((List<?>) out.get("columns")).size());

        // 自定义列可保存进视图配置
        when(mapper.selectOne(any())).thenReturn(null);
        service.saveDefault("sale_order", json("{\"columns\":"
                + "[{\"key\":\"docNo\",\"visible\":true},{\"key\":\"ext.cf_ab12cd34\",\"visible\":true,\"width\":150}]}"));
        ArgumentCaptor<SysViewPref> captor = ArgumentCaptor.forClass(SysViewPref.class);
        verify(mapper).insert(captor.capture());
        assertTrue(captor.getValue().getConfigJson().contains("ext.cf_ab12cd34"));

        // 未注册的自定义列 key 仍被拒绝
        BizException e = assertThrows(BizException.class, () -> service.saveDefault("sale_order",
                json("{\"columns\":[{\"key\":\"ext.cf_ghost\",\"visible\":true}]}")));
        assertEquals(400, e.getCode());
    }
}
