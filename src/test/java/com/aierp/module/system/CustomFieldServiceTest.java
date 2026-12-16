package com.aierp.module.system;

import com.aierp.common.exception.BizException;
import com.aierp.common.view.ColumnMeta;
import com.aierp.common.view.TableColumnRegistry;
import com.aierp.module.system.dto.CustomFieldCreateReq;
import com.aierp.module.system.entity.SysCustomField;
import com.aierp.module.system.mapper.SysCustomFieldMapper;
import com.aierp.module.system.service.CustomFieldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户自定义列（添加列）：元数据校验 / 列注册表合并 / 单据值校验。
 */
class CustomFieldServiceTest {

    private SysCustomFieldMapper mapper;
    private CustomFieldService service;

    @BeforeEach
    void setUp() {
        mapper = Mockito.mock(SysCustomFieldMapper.class);
        service = new CustomFieldService(mapper, new TableColumnRegistry());
    }

    private SysCustomField field(Long id, String tableKey, String fieldKey, String label,
                                 String type, String optionsJson, boolean required, String def, boolean enabled) {
        SysCustomField f = new SysCustomField();
        f.setId(id);
        f.setTableKey(tableKey);
        f.setFieldKey(fieldKey);
        f.setLabel(label);
        f.setFieldType(type);
        f.setOptionsJson(optionsJson);
        f.setIsRequired(required ? 1 : 0);
        f.setDefaultValue(def);
        f.setSortNo(10);
        f.setIsEnabled(enabled ? 1 : 0);
        return f;
    }

    private CustomFieldCreateReq req(String label, String type) {
        CustomFieldCreateReq r = new CustomFieldCreateReq();
        r.setLabel(label);
        r.setFieldType(type);
        return r;
    }

    @Test
    void createGeneratesKeySortAndReturnsCreated() {
        when(mapper.selectList(any())).thenReturn(List.of(
                field(1L, "sale_order", "cf_11111111", "旧列", "text", null, false, null, true)));

        Map<String, Object> out = service.create("sale_order", req(" 项目号 ", "text"));

        ArgumentCaptor<SysCustomField> captor = ArgumentCaptor.forClass(SysCustomField.class);
        verify(mapper).insert(captor.capture());
        SysCustomField saved = captor.getValue();
        assertTrue(saved.getFieldKey().startsWith("cf_"));
        assertEquals("项目号", saved.getLabel());
        assertEquals("sale_order", saved.getTableKey());
        assertEquals(20, saved.getSortNo());
        assertEquals(0, saved.getIsRequired());
        assertNull(saved.getOptionsJson());
        assertEquals(1, saved.getIsEnabled());
        assertEquals("项目号", ((Map<?, ?>) out.get("created")).get("label"));
    }

    @Test
    void createValidatesLabelTypeOptionsAndDuplicates() {
        when(mapper.selectList(any())).thenReturn(List.of());

        assertEquals(400, assertThrows(BizException.class,
                () -> service.create("sale_order", req("  ", "text"))).getCode());
        assertEquals(400, assertThrows(BizException.class,
                () -> service.create("sale_order", req("附件", "file"))).getCode());

        CustomFieldCreateReq noOptions = req("等级", "select");
        assertEquals(400, assertThrows(BizException.class,
                () -> service.create("sale_order", noOptions)).getCode());

        CustomFieldCreateReq badNumberDefault = req("数量", "number");
        badNumberDefault.setDefaultValue("abc");
        assertEquals(400, assertThrows(BizException.class,
                () -> service.create("sale_order", badNumberDefault)).getCode());

        when(mapper.selectList(any())).thenReturn(List.of(
                field(2L, "sale_order", "cf_22222222", "项目号", "text", null, false, null, true)));
        assertEquals(409, assertThrows(BizException.class,
                () -> service.create("sale_order", req(" 项目号 ", "text"))).getCode());
    }

    @Test
    void createRejectsUnknownTable() {
        assertEquals(404, assertThrows(BizException.class,
                () -> service.create("nope_table", req("X", "text"))).getCode());
    }

    @Test
    void selectOptionsAreStoredForSelectType() {
        when(mapper.selectList(any())).thenReturn(List.of());
        CustomFieldCreateReq r = req("等级", "select");
        r.setOptions(List.of(" A ", "B", "A", ""));

        Map<String, Object> out = service.create("purchase_order", r);

        ArgumentCaptor<SysCustomField> captor = ArgumentCaptor.forClass(SysCustomField.class);
        verify(mapper).insert(captor.capture());
        assertEquals("[\"A\",\"B\"]", captor.getValue().getOptionsJson());
        assertEquals(List.of("A", "B"), ((Map<?, ?>) out.get("created")).get("options"));
    }

    @Test
    void columnMetaMapsTypesAndSkipsDisabled() {
        when(mapper.selectList(any())).thenReturn(List.of(
                field(1L, "sale_order", "cf_aaaa1111", "预算", "number", null, false, null, true),
                field(2L, "sale_order", "cf_bbbb2222", "已停用", "text", null, false, null, false)));

        List<ColumnMeta> cols = service.columnMeta("sale_order");

        assertEquals(1, cols.size());
        assertEquals("ext.cf_aaaa1111", cols.get(0).key());
        assertEquals("预算", cols.get(0).label());
        assertEquals(ColumnMeta.TYPE_NUMBER, cols.get(0).type());
        assertEquals("right", cols.get(0).align());
        assertTrue(!cols.get(0).visibleByDefault());
    }

    @Test
    void validateExtRequiredTypesDefaultsAndUnknownKeys() {
        when(mapper.selectList(any())).thenReturn(List.of(
                field(1L, "sale_order", "cf_num00001", "预算", "number", null, true, null, true),
                field(2L, "sale_order", "cf_sel00002", "等级", "select", "[\"A\",\"B\"]", false, null, true),
                field(3L, "sale_order", "cf_txt00003", "备注2", "text", null, false, "默认值", true)));

        // 必填缺失
        assertEquals(400, assertThrows(BizException.class,
                () -> service.validateAndNormalizeExt("sale_order", Map.of())).getCode());
        // 数字类型不符
        assertEquals(400, assertThrows(BizException.class,
                () -> service.validateAndNormalizeExt("sale_order", Map.of("cf_num00001", "abc"))).getCode());
        // 下拉选项外值
        assertEquals(400, assertThrows(BizException.class,
                () -> service.validateAndNormalizeExt("sale_order",
                        Map.of("cf_num00001", "1", "cf_sel00002", "C"))).getCode());

        Map<String, Object> out = service.validateAndNormalizeExt("sale_order", Map.of(
                "cf_num00001", "12.5",
                "cf_unknown9", "应被丢弃",
                "cf_txt00003", ""));

        assertEquals(new BigDecimal("12.5"), out.get("cf_num00001"));
        assertEquals("默认值", out.get("cf_txt00003")); // 空值应用默认值
        assertEquals(2, out.size()); // 未知键被丢弃
    }

    @Test
    void deleteChecksExistenceAndReturnsRemainingFields() {
        assertEquals(404, assertThrows(BizException.class, () -> service.delete(99L)).getCode());

        when(mapper.selectById(3L)).thenReturn(
                field(3L, "sale_order", "cf_cccc3333", "临时列", "text", null, false, null, true));
        when(mapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> out = service.delete(3L);

        verify(mapper).deleteById(3L);
        assertEquals("sale_order", out.get("tableKey"));
        assertEquals(List.of(), out.get("fields"));
    }
}
