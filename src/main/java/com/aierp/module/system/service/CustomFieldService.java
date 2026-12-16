package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.view.ColumnMeta;
import com.aierp.common.view.TableColumnRegistry;
import com.aierp.module.system.dto.CustomFieldCreateReq;
import com.aierp.module.system.dto.CustomFieldUpdateReq;
import com.aierp.module.system.entity.SysCustomField;
import com.aierp.module.system.mapper.SysCustomFieldMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 用户自定义列（U8「自定义项」等价物，用户视角 P1）。
 * - 元数据：sys_custom_field（列名/类型/选项/必填/默认值），每人可添加列；
 * - 数据：业务表 ext_json 存 {field_key: value}，随单据创建写入、列表读取回显；
 * - 与视图偏好联动：columnMeta 合并进列注册表，"ext.xxx" 列可参与显隐/排序/宽度/视图。
 */
@Service
public class CustomFieldService {

    public static final String TYPE_TEXT = "text";
    public static final String TYPE_NUMBER = "number";
    public static final String TYPE_DATE = "date";
    public static final String TYPE_BOOL = "bool";
    public static final String TYPE_SELECT = "select";

    private static final Set<String> TYPES = Set.of(TYPE_TEXT, TYPE_NUMBER, TYPE_DATE, TYPE_BOOL, TYPE_SELECT);
    private static final int MAX_FIELDS_PER_TABLE = 50;
    private static final int MAX_LABEL_LEN = 20;
    private static final int MAX_OPTION_LEN = 30;
    private static final int MAX_OPTIONS = 50;
    private static final int MAX_TEXT_LEN = 200;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SysCustomFieldMapper mapper;
    private final TableColumnRegistry registry;

    public CustomFieldService(SysCustomFieldMapper mapper, TableColumnRegistry registry) {
        this.mapper = mapper;
        this.registry = registry;
    }

    /* ==================== 元数据 CRUD ==================== */

    public Map<String, Object> list(String tableKey) {
        validateTable(tableKey);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tableKey", tableKey);
        out.put("fields", listEntities(tableKey).stream().map(this::vo).toList());
        return out;
    }

    public Map<String, Object> create(String tableKey, CustomFieldCreateReq req) {
        validateTable(tableKey);
        String label = cleanLabel(req == null ? null : req.getLabel());
        String type = validateType(req == null ? null : req.getFieldType());
        List<String> options = validateOptions(type, req == null ? null : req.getOptions());
        String def = validateDefault(type, options, req == null ? null : req.getDefaultValue());
        boolean required = req != null && Boolean.TRUE.equals(req.getRequired());

        List<SysCustomField> existing = listEntities(tableKey);
        if (existing.size() >= MAX_FIELDS_PER_TABLE) {
            throw new BizException(400, "自定义列数量已达上限（" + MAX_FIELDS_PER_TABLE + "）");
        }
        for (SysCustomField f : existing) {
            if (f.getLabel().equalsIgnoreCase(label)) {
                throw new BizException(409, "列名已存在: " + label);
            }
        }
        int sortNo = existing.stream().mapToInt(f -> f.getSortNo() == null ? 0 : f.getSortNo()).max().orElse(0) + 10;

        SysCustomField row = new SysCustomField();
        row.setTableKey(tableKey);
        row.setLabel(label);
        row.setFieldType(type);
        row.setOptionsJson(options.isEmpty() ? null : writeJson(options));
        row.setIsRequired(required ? 1 : 0);
        row.setDefaultValue(def);
        row.setSortNo(sortNo);
        row.setIsEnabled(1);
        for (int i = 0; i < 3; i++) {
            row.setFieldKey("cf_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
            try {
                mapper.insert(row);
                Map<String, Object> out = list(tableKey);
                out.put("created", vo(row));
                return out;
            } catch (DuplicateKeyException ignore) {
                // 编码碰撞概率极低，重试
            }
        }
        throw new BizException(409, "自定义列编码冲突，请重试");
    }

    public Map<String, Object> update(Long id, CustomFieldUpdateReq req) {
        SysCustomField row = id == null ? null : mapper.selectById(id);
        if (row == null) {
            throw new BizException(404, "自定义列不存在");
        }
        if (req == null) {
            throw new BizException(400, "参数不能为空");
        }
        if (req.getFieldType() != null && !req.getFieldType().equals(row.getFieldType())) {
            throw new BizException(400, "字段类型不可修改，请删除后重建");
        }
        String label = req.getLabel() == null ? row.getLabel() : cleanLabel(req.getLabel());
        for (SysCustomField f : listEntities(row.getTableKey())) {
            if (!f.getId().equals(id) && f.getLabel().equalsIgnoreCase(label)) {
                throw new BizException(409, "列名已存在: " + label);
            }
        }
        List<String> options = req.getOptions() == null
                ? parseOptions(row.getOptionsJson())
                : validateOptions(row.getFieldType(), req.getOptions());
        String def = validateDefault(row.getFieldType(), options, req.getDefaultValue());
        row.setLabel(label);
        if (req.getOptions() != null) {
            row.setOptionsJson(options.isEmpty() ? null : writeJson(options));
        }
        if (req.getRequired() != null) {
            row.setIsRequired(req.getRequired() ? 1 : 0);
        }
        row.setDefaultValue(def);
        if (req.getSortNo() != null) {
            if (req.getSortNo() < 0) {
                throw new BizException(400, "sortNo 不能为负");
            }
            row.setSortNo(req.getSortNo());
        }
        if (req.getEnabled() != null) {
            row.setIsEnabled(req.getEnabled() ? 1 : 0);
        }
        mapper.updateById(row);
        Map<String, Object> out = list(row.getTableKey());
        out.put("updated", vo(row));
        return out;
    }

    public Map<String, Object> delete(Long id) {
        SysCustomField row = id == null ? null : mapper.selectById(id);
        if (row == null) {
            throw new BizException(404, "自定义列不存在");
        }
        mapper.deleteById(id);
        return list(row.getTableKey());
    }

    /* ==================== 与列注册表 / 单据联动 ==================== */

    /** 合并进列注册表：key="ext.<fieldKey>"，默认不勾选（用户添加后在抽屉里勾选显示） */
    public List<ColumnMeta> columnMeta(String tableKey) {
        if (tableKey == null || !registry.tableKeys().contains(tableKey)) {
            return List.of();
        }
        return listEntities(tableKey).stream()
                .filter(f -> Integer.valueOf(1).equals(f.getIsEnabled()))
                .map(f -> new ColumnMeta(
                        "ext." + f.getFieldKey(),
                        f.getLabel(),
                        metaType(f.getFieldType()),
                        TYPE_NUMBER.equals(f.getFieldType()) ? 130 : 120,
                        TYPE_NUMBER.equals(f.getFieldType()) ? "right" : "left",
                        false,
                        null))
                .toList();
    }

    /** 单据保存前校验/规范化自定义字段：未知键丢弃、空值应用默认值、必填缺失/类型不符 400 */
    public Map<String, Object> validateAndNormalizeExt(String tableKey, Map<String, Object> ext) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (SysCustomField f : listEntities(tableKey)) {
            if (!Integer.valueOf(1).equals(f.getIsEnabled())) {
                continue;
            }
            Object raw = ext == null ? null : ext.get(f.getFieldKey());
            String text = raw == null ? null : String.valueOf(raw).trim();
            if (text == null || text.isEmpty() || "null".equals(text)) {
                if (Integer.valueOf(1).equals(f.getIsRequired())) {
                    throw new BizException(400, "「" + f.getLabel() + "」为必填");
                }
                String def = f.getDefaultValue();
                if (def != null && !def.isBlank()) {
                    out.put(f.getFieldKey(), coerce(f, def));
                }
                continue;
            }
            out.put(f.getFieldKey(), coerce(f, text));
        }
        return out;
    }

    public String serializeExt(Map<String, Object> ext) {
        if (ext == null || ext.isEmpty()) {
            return null;
        }
        return writeJson(ext);
    }

    public Map<String, Object> parseExt(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    /* ==================== 内部 ==================== */

    private void validateTable(String tableKey) {
        registry.columnsOf(tableKey); // 未知表格抛 404
    }

    private List<SysCustomField> listEntities(String tableKey) {
        return mapper.selectList(new LambdaQueryWrapper<SysCustomField>()
                .eq(SysCustomField::getTableKey, tableKey)
                .orderByAsc(SysCustomField::getSortNo)
                .orderByAsc(SysCustomField::getId));
    }

    private Object coerce(SysCustomField f, String text) {
        switch (f.getFieldType()) {
            case TYPE_NUMBER:
                try {
                    return new BigDecimal(text);
                } catch (NumberFormatException e) {
                    throw new BizException(400, "「" + f.getLabel() + "」应为数字: " + text);
                }
            case TYPE_DATE:
                try {
                    return LocalDate.parse(text).toString();
                } catch (Exception e) {
                    throw new BizException(400, "「" + f.getLabel() + "」应为日期(yyyy-MM-dd): " + text);
                }
            case TYPE_BOOL:
                if ("true".equalsIgnoreCase(text) || "是".equals(text)) {
                    return Boolean.TRUE;
                }
                if ("false".equalsIgnoreCase(text) || "否".equals(text)) {
                    return Boolean.FALSE;
                }
                throw new BizException(400, "「" + f.getLabel() + "」应为 是/否: " + text);
            case TYPE_SELECT:
                if (!parseOptions(f.getOptionsJson()).contains(text)) {
                    throw new BizException(400, "「" + f.getLabel() + "」取值不在选项中: " + text);
                }
                return text;
            default:
                if (text.length() > MAX_TEXT_LEN) {
                    throw new BizException(400, "「" + f.getLabel() + "」最长 " + MAX_TEXT_LEN + " 字");
                }
                return text;
        }
    }

    private String cleanLabel(String label) {
        String clean = label == null ? "" : label.trim();
        if (clean.isEmpty()) {
            throw new BizException(400, "列名不能为空");
        }
        if (clean.length() > MAX_LABEL_LEN) {
            throw new BizException(400, "列名最长 " + MAX_LABEL_LEN + " 字");
        }
        return clean;
    }

    private String validateType(String type) {
        String clean = type == null ? "" : type.trim();
        if (!TYPES.contains(clean)) {
            throw new BizException(400, "类型非法: " + type + "（支持 text/number/date/bool/select）");
        }
        return clean;
    }

    private List<String> validateOptions(String type, List<String> options) {
        if (!TYPE_SELECT.equals(type)) {
            return List.of();
        }
        Set<String> cleaned = new LinkedHashSet<>();
        for (String o : options == null ? List.<String>of() : options) {
            String clean = o == null ? "" : o.trim();
            if (clean.isEmpty()) {
                continue;
            }
            if (clean.length() > MAX_OPTION_LEN) {
                throw new BizException(400, "选项最长 " + MAX_OPTION_LEN + " 字: " + clean);
            }
            cleaned.add(clean);
        }
        if (cleaned.isEmpty()) {
            throw new BizException(400, "下拉选择必须提供至少一个选项");
        }
        if (cleaned.size() > MAX_OPTIONS) {
            throw new BizException(400, "选项数量超限（>" + MAX_OPTIONS + "）");
        }
        return new ArrayList<>(cleaned);
    }

    private String validateDefault(String type, List<String> options, String def) {
        if (def == null || def.isBlank()) {
            return null;
        }
        String clean = def.trim();
        if (TYPE_SELECT.equals(type) && !options.contains(clean)) {
            throw new BizException(400, "默认值不在选项中: " + clean);
        }
        if (TYPE_NUMBER.equals(type)) {
            try {
                new BigDecimal(clean);
            } catch (NumberFormatException e) {
                throw new BizException(400, "默认值应为数字: " + clean);
            }
        }
        if (TYPE_DATE.equals(type)) {
            try {
                LocalDate.parse(clean);
            } catch (Exception e) {
                throw new BizException(400, "默认值应为日期(yyyy-MM-dd): " + clean);
            }
        }
        if (TYPE_BOOL.equals(type)) {
            if (!"true".equalsIgnoreCase(clean) && !"false".equalsIgnoreCase(clean)
                    && !"是".equals(clean) && !"否".equals(clean)) {
                throw new BizException(400, "默认值应为 是/否: " + clean);
            }
        }
        if (TYPE_TEXT.equals(type) && clean.length() > MAX_TEXT_LEN) {
            throw new BizException(400, "默认值最长 " + MAX_TEXT_LEN + " 字");
        }
        return clean;
    }

    private List<String> parseOptions(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    private String metaType(String fieldType) {
        return switch (fieldType) {
            case TYPE_NUMBER -> ColumnMeta.TYPE_NUMBER;
            case TYPE_DATE -> ColumnMeta.TYPE_DATE;
            default -> ColumnMeta.TYPE_TEXT;
        };
    }

    private String writeJson(Object o) {
        try {
            return MAPPER.writeValueAsString(o);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    private Map<String, Object> vo(SysCustomField f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", f.getId());
        m.put("tableKey", f.getTableKey());
        m.put("fieldKey", f.getFieldKey());
        m.put("label", f.getLabel());
        m.put("fieldType", f.getFieldType());
        m.put("options", parseOptions(f.getOptionsJson()));
        m.put("required", Integer.valueOf(1).equals(f.getIsRequired()));
        m.put("defaultValue", f.getDefaultValue());
        m.put("sortNo", f.getSortNo());
        m.put("enabled", Integer.valueOf(1).equals(f.getIsEnabled()));
        return m;
    }
}
