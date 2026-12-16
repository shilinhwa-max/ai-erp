package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.system.dto.ModuleFieldReq;
import com.aierp.module.system.dto.ModuleRecordReq;
import com.aierp.module.system.entity.SysModule;
import com.aierp.module.system.entity.SysModuleField;
import com.aierp.module.system.entity.SysModuleRecord;
import com.aierp.module.system.mapper.SysModuleFieldMapper;
import com.aierp.module.system.mapper.SysModuleMapper;
import com.aierp.module.system.mapper.SysModuleRecordMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 模块工作台（Module Studio）：让任意模块都能被用户自定义字段并真正落地使用。
 * <p>
 * 设计要点：
 * 1. 字段定义与记录数据解耦（sys_module_field / sys_module_record.data_json），
 * 增删字段不需要 DDL，历史数据保留在 JSON 中；
 * 2. 保存字段采用「整体覆盖」语义，前端一次提交完整清单，后端按 fieldKey 增量更新、其余逻辑删除；
 * 3. 记录标题自动取自 is_title 字段，保证列表首列永远有可读内容。
 */
@Service
public class ModuleStudioService {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> TYPES = Set.of(
            "text", "textarea", "number", "date", "datetime", "select", "bool");
    private static final Set<String> STATUS = Set.of("open", "doing", "done", "closed");
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern CSV_NUMBER = Pattern.compile("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?");

    private final SysModuleMapper moduleMapper;
    private final SysModuleFieldMapper fieldMapper;
    private final SysModuleRecordMapper recordMapper;

    public ModuleStudioService(SysModuleMapper moduleMapper, SysModuleFieldMapper fieldMapper,
                               SysModuleRecordMapper recordMapper) {
        this.moduleMapper = moduleMapper;
        this.fieldMapper = fieldMapper;
        this.recordMapper = recordMapper;
    }

    /* ==================== schema ==================== */

    public Map<String, Object> schema(String moduleCode) {
        SysModule m = requireModule(moduleCode);
        List<SysModuleField> fields = fields(moduleCode);
        long total = count(moduleCode, null, null);
        long open = count(moduleCode, null, "open") + count(moduleCode, null, "doing");

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", m.getModuleCode());
        r.put("name", m.getName());
        r.put("displayName", display(m.getCustomName(), m.getName()));
        r.put("groupCode", m.getGroupCode());
        r.put("kind", m.getKind());
        r.put("template", m.getTemplate());
        r.put("description", m.getDescription());
        r.put("fields", fields.stream().map(this::fieldView).toList());
        r.put("fieldCount", fields.size());
        r.put("recordCount", total);
        r.put("openCount", open);
        r.put("presets", presets(m.getTemplate()));
        return r;
    }

    public List<SysModuleField> fields(String moduleCode) {
        List<SysModuleField> list = fieldMapper.selectList(new LambdaQueryWrapper<SysModuleField>()
                .eq(SysModuleField::getModuleCode, moduleCode)
                .eq(SysModuleField::getIsDeleted, 0)
                .orderByAsc(SysModuleField::getSortNo)
                .orderByAsc(SysModuleField::getId));
        return list == null ? List.of() : list;
    }

    /* ==================== 字段设计 ==================== */

    @Transactional
    public Map<String, Object> saveFields(String moduleCode, List<ModuleFieldReq> reqs) {
        requireModule(moduleCode);
        if (reqs == null) {
            throw new BizException(400, "字段清单不能为空");
        }
        if (reqs.size() > 40) {
            throw new BizException(400, "单个模块最多 40 个字段");
        }
        Long uid = CurrentUser.id();
        List<SysModuleField> existing = fields(moduleCode);
        Map<String, SysModuleField> byKey = new LinkedHashMap<>();
        for (SysModuleField f : existing) {
            byKey.put(f.getFieldKey(), f);
        }
        Set<String> keep = new LinkedHashSet<>();
        Set<String> labels = new HashSet<>();
        int index = 0;
        for (ModuleFieldReq req : reqs) {
            String label = req.getLabel() == null ? "" : req.getLabel().trim();
            if (label.isEmpty()) {
                throw new BizException(400, "第 " + (index + 1) + " 个字段缺少名称");
            }
            if (label.length() > 32) {
                throw new BizException(400, "字段名称最长 32 个字：" + label);
            }
            if (!labels.add(label)) {
                throw new BizException(400, "字段名称重复：" + label);
            }
            String type = req.getFieldType() == null ? "text" : req.getFieldType().trim();
            if (!TYPES.contains(type)) {
                throw new BizException(400, "不支持的字段类型：" + type);
            }
            String key = req.getFieldKey() == null ? "" : req.getFieldKey().trim();
            if (key.isEmpty()) {
                key = newFieldKey(keep);
            }
            keep.add(key);
            SysModuleField f = byKey.get(key);
            boolean isNew = f == null;
            if (isNew) {
                f = new SysModuleField();
                f.setModuleCode(moduleCode);
                f.setFieldKey(key);
                f.setIsDeleted(0);
                f.setCreateBy(uid);
            }
            f.setLabel(label);
            f.setFieldType(type);
            f.setOptionsJson(req.getOptions() == null || req.getOptions().isEmpty()
                    ? null : toJson(req.getOptions()));
            f.setPlaceholder(trimTo(req.getPlaceholder(), 60));
            f.setDefaultValue(trimTo(req.getDefaultValue(), 255));
            f.setIsRequired(Boolean.TRUE.equals(req.getRequired()) ? 1 : 0);
            f.setIsTitle(Boolean.TRUE.equals(req.getTitle()) ? 1 : 0);
            f.setWidth(req.getWidth() == null || req.getWidth() < 60 ? 160 : Math.min(req.getWidth(), 480));
            f.setSortNo(req.getSortNo() == null ? (index + 1) * 10 : req.getSortNo());
            f.setIsSystem(Boolean.TRUE.equals(req.getSystem()) ? 1 : 0);
            f.setUpdateBy(uid);
            if (isNew) {
                fieldMapper.insert(f);
            } else {
                fieldMapper.updateById(f);
            }
            index++;
        }
        // 未提交的旧字段逻辑删除（历史 data_json 值保留）
        for (SysModuleField f : existing) {
            if (!keep.contains(f.getFieldKey())) {
                fieldMapper.update(null, new LambdaUpdateWrapper<SysModuleField>()
                        .eq(SysModuleField::getId, f.getId())
                        .set(SysModuleField::getIsDeleted, 1)
                        .set(SysModuleField::getUpdateBy, uid));
            }
        }
        // 保证有且只有一个主标题字段
        List<SysModuleField> after = fields(moduleCode);
        if (!after.isEmpty() && after.stream().noneMatch(f -> f.getIsTitle() != null && f.getIsTitle() == 1)) {
            fieldMapper.update(null, new LambdaUpdateWrapper<SysModuleField>()
                    .eq(SysModuleField::getId, after.get(0).getId())
                    .set(SysModuleField::getIsTitle, 1));
        }
        return schema(moduleCode);
    }

    /** 套用模板字段（覆盖现有字段，供空白模块一键开工） */
    @Transactional
    public Map<String, Object> applyPreset(String moduleCode, String presetKey) {
        SysModule m = requireModule(moduleCode);
        String key = presetKey == null || presetKey.isBlank() ? m.getTemplate() : presetKey;
        List<Map<String, Object>> defs = presetFields(key);
        List<ModuleFieldReq> reqs = new ArrayList<>();
        int i = 0;
        for (Map<String, Object> d : defs) {
            ModuleFieldReq r = new ModuleFieldReq();
            r.setLabel((String) d.get("label"));
            r.setFieldType((String) d.get("type"));
            @SuppressWarnings("unchecked")
            List<String> opts = (List<String>) d.get("options");
            r.setOptions(opts);
            r.setTitle(i == 0);
            r.setSortNo((i + 1) * 10);
            reqs.add(r);
            i++;
        }
        return saveFields(moduleCode, reqs);
    }

    /* ==================== 记录 ==================== */

    public Map<String, Object> listRecords(String moduleCode, String keyword, String status,
                                           long page, long size) {
        requireModule(moduleCode);
        long p = Math.max(1, page);
        long s = Math.min(Math.max(1, size), 200);
        LambdaQueryWrapper<SysModuleRecord> w = new LambdaQueryWrapper<SysModuleRecord>()
                .eq(SysModuleRecord::getModuleCode, moduleCode)
                .eq(SysModuleRecord::getIsDeleted, 0);
        if (status != null && !status.isBlank()) {
            w.eq(SysModuleRecord::getStatus, status.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.and(x -> x.like(SysModuleRecord::getTitle, kw)
                    .or().like(SysModuleRecord::getRemark, kw)
                    .or().like(SysModuleRecord::getDataJson, kw));
        }
        w.orderByDesc(SysModuleRecord::getId);
        Page<SysModuleRecord> result = recordMapper.selectPage(new Page<>(p, s), w);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SysModuleRecord r : result.getRecords()) {
            rows.add(recordView(r));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("records", rows);
        out.put("total", result.getTotal());
        out.put("page", p);
        out.put("size", s);
        return out;
    }

    @Transactional
    public Map<String, Object> createRecord(String moduleCode, ModuleRecordReq req) {
        requireModule(moduleCode);
        List<SysModuleField> fields = fields(moduleCode);
        Map<String, Object> data = normalize(fields, req.getData());
        validateRequired(fields, data);
        SysModuleRecord r = new SysModuleRecord();
        r.setModuleCode(moduleCode);
        r.setStatus(normalizeStatus(req.getStatus()));
        r.setDataJson(toJson(data));
        r.setRemark(trimTo(req.getRemark(), 500));
        r.setTitle(resolveTitle(fields, data, req.getTitle()));
        r.setCreateBy(CurrentUser.id());
        r.setUpdateBy(CurrentUser.id());
        r.setIsDeleted(0);
        LocalDateTime now = LocalDateTime.now();
        r.setCreateTime(now);
        r.setUpdateTime(now);
        recordMapper.insert(r);
        return recordView(r);
    }

    @Transactional
    public Map<String, Object> updateRecord(String moduleCode, Long id, ModuleRecordReq req) {
        requireModule(moduleCode);
        SysModuleRecord r = requireRecord(moduleCode, id);
        List<SysModuleField> fields = fields(moduleCode);
        Map<String, Object> data = normalize(fields, req.getData());
        validateRequired(fields, data);
        r.setStatus(normalizeStatus(req.getStatus()));
        r.setDataJson(toJson(data));
        r.setRemark(trimTo(req.getRemark(), 500));
        r.setTitle(resolveTitle(fields, data, req.getTitle()));
        r.setUpdateBy(CurrentUser.id());
        r.setUpdateTime(LocalDateTime.now());
        recordMapper.updateById(r);
        return recordView(r);
    }

    @Transactional
    public Map<String, Object> deleteRecord(String moduleCode, Long id) {
        SysModuleRecord r = requireRecord(moduleCode, id);
        recordMapper.update(null, new LambdaUpdateWrapper<SysModuleRecord>()
                .eq(SysModuleRecord::getId, r.getId())
                .set(SysModuleRecord::getIsDeleted, 1)
                .set(SysModuleRecord::getUpdateBy, CurrentUser.id()));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("deleted", true);
        return out;
    }

    /** CSV 导出（带 BOM，Excel 直接可读） */
    public String exportCsv(String moduleCode) {
        requireModule(moduleCode);
        List<SysModuleField> fields = fields(moduleCode);
        List<SysModuleRecord> rows = recordMapper.selectList(new LambdaQueryWrapper<SysModuleRecord>()
                .eq(SysModuleRecord::getModuleCode, moduleCode)
                .eq(SysModuleRecord::getIsDeleted, 0)
                .orderByAsc(SysModuleRecord::getId));
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("状态,创建时间,更新时间,备注");
        for (SysModuleField f : fields) {
            sb.append(',').append(csv(f.getLabel()));
        }
        sb.append('\n');
        for (SysModuleRecord r : rows) {
            Map<String, Object> data = parseJson(r.getDataJson());
            sb.append(csv(statusCn(r.getStatus())))
                    .append(',').append(csv(r.getCreateTime() == null ? "" : TS.format(r.getCreateTime())))
                    .append(',').append(csv(r.getUpdateTime() == null ? "" : TS.format(r.getUpdateTime())))
                    .append(',').append(csv(r.getRemark() == null ? "" : r.getRemark()));
            for (SysModuleField f : fields) {
                Object v = data.get(f.getFieldKey());
                sb.append(',').append(csv(formatValue(f, v)));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /* ==================== 内部 ==================== */

    private SysModule requireModule(String code) {
        if (code == null || code.isBlank()) {
            throw new BizException(400, "模块编码不能为空");
        }
        SysModule m = moduleMapper.selectOne(new LambdaQueryWrapper<SysModule>()
                .eq(SysModule::getModuleCode, code.trim()));
        if (m == null) {
            throw new BizException(404, "模块不存在：" + code);
        }
        return m;
    }

    private SysModuleRecord requireRecord(String moduleCode, Long id) {
        SysModuleRecord r = recordMapper.selectById(id);
        if (r == null || r.getIsDeleted() != null && r.getIsDeleted() == 1
                || !moduleCode.equals(r.getModuleCode())) {
            throw new BizException(404, "记录不存在");
        }
        return r;
    }

    private long count(String moduleCode, String status, String statusEq) {
        LambdaQueryWrapper<SysModuleRecord> w = new LambdaQueryWrapper<SysModuleRecord>()
                .eq(SysModuleRecord::getModuleCode, moduleCode)
                .eq(SysModuleRecord::getIsDeleted, 0);
        if (statusEq != null) {
            w.eq(SysModuleRecord::getStatus, statusEq);
        }
        Long c = recordMapper.selectCount(w);
        return c == null ? 0 : c;
    }

    private Map<String, Object> fieldView(SysModuleField f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fieldKey", f.getFieldKey());
        m.put("label", f.getLabel());
        m.put("fieldType", f.getFieldType());
        m.put("options", parseList(f.getOptionsJson()));
        m.put("placeholder", f.getPlaceholder());
        m.put("defaultValue", f.getDefaultValue());
        m.put("required", f.getIsRequired() != null && f.getIsRequired() == 1);
        m.put("title", f.getIsTitle() != null && f.getIsTitle() == 1);
        m.put("width", f.getWidth());
        m.put("sortNo", f.getSortNo());
        m.put("system", f.getIsSystem() != null && f.getIsSystem() == 1);
        return m;
    }

    private Map<String, Object> recordView(SysModuleRecord r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("moduleCode", r.getModuleCode());
        m.put("title", r.getTitle());
        m.put("status", r.getStatus());
        m.put("statusLabel", statusCn(r.getStatus()));
        m.put("data", parseJson(r.getDataJson()));
        m.put("remark", r.getRemark());
        m.put("createTime", r.getCreateTime() == null ? null : TS.format(r.getCreateTime()));
        m.put("updateTime", r.getUpdateTime() == null ? null : TS.format(r.getUpdateTime()));
        return m;
    }

    /** 只保留当前字段定义内的键，并按字段类型做轻量规整 */
    private Map<String, Object> normalize(List<SysModuleField> fields, Map<String, Object> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (raw == null) {
            return out;
        }
        for (SysModuleField f : fields) {
            Object v = raw.get(f.getFieldKey());
            if (v == null || (v instanceof String s && s.isBlank())) {
                continue;
            }
            if ("bool".equals(f.getFieldType())) {
                out.put(f.getFieldKey(), Boolean.parseBoolean(String.valueOf(v)));
            } else if ("number".equals(f.getFieldType())) {
                try {
                    out.put(f.getFieldKey(), new java.math.BigDecimal(String.valueOf(v).trim()));
                } catch (Exception e) {
                    throw new BizException(400, "「" + f.getLabel() + "」必须是数字");
                }
            } else {
                out.put(f.getFieldKey(), String.valueOf(v).trim());
            }
        }
        return out;
    }

    private void validateRequired(List<SysModuleField> fields, Map<String, Object> data) {
        for (SysModuleField f : fields) {
            if (f.getIsRequired() != null && f.getIsRequired() == 1 && !data.containsKey(f.getFieldKey())) {
                throw new BizException(400, "「" + f.getLabel() + "」为必填项");
            }
        }
    }

    private String resolveTitle(List<SysModuleField> fields, Map<String, Object> data, String explicit) {
        if (explicit != null && !explicit.isBlank()) {
            return trimTo(explicit, 255);
        }
        for (SysModuleField f : fields) {
            if (f.getIsTitle() != null && f.getIsTitle() == 1) {
                Object v = data.get(f.getFieldKey());
                if (v != null && !String.valueOf(v).isBlank()) {
                    return trimTo(String.valueOf(v), 255);
                }
            }
        }
        for (SysModuleField f : fields) {
            Object v = data.get(f.getFieldKey());
            if (v != null && !String.valueOf(v).isBlank()) {
                return trimTo(String.valueOf(v), 255);
            }
        }
        return "未命名记录";
    }

    private String normalizeStatus(String status) {
        String s = status == null ? "" : status.trim();
        if (s.isEmpty()) {
            return "open";
        }
        if (!STATUS.contains(s)) {
            throw new BizException(400, "不支持的状态：" + s);
        }
        return s;
    }

    private String statusCn(String status) {
        if (status == null) {
            return "待处理";
        }
        return switch (status) {
            case "doing" -> "进行中";
            case "done" -> "已完成";
            case "closed" -> "已关闭";
            default -> "待处理";
        };
    }

    private String formatValue(SysModuleField f, Object v) {
        if (v == null) {
            return "";
        }
        if ("bool".equals(f.getFieldType())) {
            return Boolean.parseBoolean(String.valueOf(v)) ? "是" : "否";
        }
        return String.valueOf(v);
    }

    private String newFieldKey(Set<String> used) {
        String key;
        do {
            key = "f_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        } while (used.contains(key));
        return key;
    }

    private List<Map<String, Object>> presets(String template) {
        List<Map<String, Object>> out = new ArrayList<>();
        String t = template == null || template.isBlank() ? "doc" : template;
        out.add(preset("按模块模板（" + t + "）", t));
        if (!"doc".equals(t)) {
            out.add(preset("通用单据台账", "doc"));
        }
        out.add(preset("主数据", "mst"));
        out.add(preset("分析指标", "ana"));
        out.add(preset("集成对接", "gw"));
        return out;
    }

    private Map<String, Object> preset(String name, String key) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.put("name", name);
        m.put("fields", presetFields(key));
        return m;
    }

    private List<Map<String, Object>> presetFields(String key) {
        String k = key == null ? "doc" : key;
        return switch (k) {
            case "mst" -> List.of(
                    f("编码", "text"), f("名称", "text"), f("规格型号", "text"),
                    f("单位", "text"), f("分类", "text"), f("状态", "select", List.of("启用", "停用")),
                    f("备注", "textarea"));
            case "led" -> List.of(
                    f("日期", "date"), f("事项", "text"), f("金额", "number"),
                    f("经办人", "text"), f("状态", "select", List.of("待处理", "进行中", "已完成")),
                    f("备注", "textarea"));
            case "flow" -> List.of(
                    f("事项", "text"), f("发起日期", "date"), f("责任人", "text"),
                    f("当前节点", "text"), f("状态", "select", List.of("待处理", "进行中", "已完成", "已关闭")),
                    f("备注", "textarea"));
            case "cfg" -> List.of(
                    f("参数名", "text"), f("参数值", "text"), f("生效日期", "date"),
                    f("状态", "select", List.of("启用", "停用")), f("备注", "textarea"));
            case "ana" -> List.of(
                    f("指标", "text"), f("周期", "text"), f("目标值", "number"),
                    f("实际值", "number"), f("达成率(%)", "number"), f("备注", "textarea"));
            case "rpt" -> List.of(
                    f("报表名称", "text"), f("周期", "select", List.of("日", "周", "月", "季", "年")),
                    f("数据来源", "text"), f("状态", "select", List.of("启用", "停用")), f("备注", "textarea"));
            case "gw" -> List.of(
                    f("系统", "text"), f("接口", "text"),
                    f("方向", "select", List.of("出站", "入站", "双向")),
                    f("频率", "text"), f("状态", "select", List.of("启用", "停用")), f("备注", "textarea"));
            default -> List.of(
                    f("标题", "text"), f("日期", "date"), f("负责人", "text"),
                    f("状态", "select", List.of("待处理", "进行中", "已完成", "已关闭")),
                    f("备注", "textarea"));
        };
    }

    private Map<String, Object> f(String label, String type) {
        return f(label, type, null);
    }

    private Map<String, Object> f(String label, String type, List<String> options) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("label", label);
        m.put("type", type);
        if (options != null) {
            m.put("options", options);
        }
        return m;
    }

    private static String display(String custom, String fallback) {
        return custom == null || custom.isBlank() ? fallback : custom;
    }

    private static String trimTo(String v, int max) {
        if (v == null) {
            return null;
        }
        String s = v.trim();
        if (s.isEmpty()) {
            return null;
        }
        return s.length() > max ? s.substring(0, max) : s;
    }

    static String csv(String v) {
        if (v == null) {
            return "";
        }
        String safe = neutralizeCsvFormula(v);
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\r") || safe.contains("\n")) {
            return '"' + safe.replace("\"", "\"\"") + '"';
        }
        return safe;
    }

    private static String neutralizeCsvFormula(String value) {
        int i = 0;
        while (i < value.length()) {
            char c = value.charAt(i);
            if (c == '\t' || c == '\r' || c == '\n') {
                return "'" + value;
            }
            if (!Character.isWhitespace(c) && !Character.isSpaceChar(c)) {
                break;
            }
            i++;
        }
        if (i == value.length()) {
            return value;
        }

        char first = value.charAt(i);
        boolean formulaPrefix = first == '=' || first == '+' || first == '@'
                || first == '-' && !CSV_NUMBER.matcher(value).matches();
        return formulaPrefix ? "'" + value : value;
    }

    private static String toJson(Object o) {
        try {
            return JSON.writeValueAsString(o);
        } catch (Exception e) {
            throw new BizException(500, "数据序列化失败");
        }
    }

    private static Map<String, Object> parseJson(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> m = JSON.readValue(json, new TypeReference<Map<String, Object>>() {
            });
            return m == null ? new LinkedHashMap<>() : m;
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private static List<String> parseList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> l = JSON.readValue(json, new TypeReference<List<String>>() {
            });
            return l == null ? List.of() : l;
        } catch (Exception e) {
            return List.of();
        }
    }

    /** 供导出时统一时间格式 */
    public static String nowText(LocalDateTime t) {
        return t == null ? "" : TS.format(t);
    }
}
