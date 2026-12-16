package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.CurrentUser;
import com.aierp.common.security.PermissionService;
import com.aierp.common.view.ColumnMeta;
import com.aierp.common.view.TableColumnRegistry;
import com.aierp.module.system.dto.ColumnPref;
import com.aierp.module.system.dto.ViewConfig;
import com.aierp.module.system.entity.SysViewPref;
import com.aierp.module.system.mapper.SysViewPrefMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 用户表格视图偏好（用户视角 P0）。
 * 读取：用户默认视图 → 与列注册表合并（过滤无权列、补齐新列）→ 无则回退注册表默认。
 * 写入：严格校验列 key 属于注册表且当前用户可见，规范化后落库。
 * 所有写操作返回与 GET 相同的完整视图数据，前端一次调用即可刷新状态。
 */
@Service
public class ViewPrefService {

    public static final String DEFAULT_VIEW_NAME = "默认视图";

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private static final int MAX_COLUMNS = 60;
    private static final int MIN_WIDTH = 40;
    private static final int MAX_WIDTH = 800;
    private static final int MIN_PAGE_SIZE = 5;
    private static final int MAX_PAGE_SIZE = 200;
    private static final int MAX_VIEWS_PER_TABLE = 20;
    private static final Set<String> DENSITIES = Set.of("comfortable", "compact");

    private final SysViewPrefMapper mapper;
    private final TableColumnRegistry registry;
    private final PermissionService permissionService;
    private final CustomFieldService customFieldService;

    public ViewPrefService(SysViewPrefMapper mapper, TableColumnRegistry registry,
                           PermissionService permissionService, CustomFieldService customFieldService) {
        this.mapper = mapper;
        this.registry = registry;
        this.permissionService = permissionService;
        this.customFieldService = customFieldService;
    }

    /* ==================== 读取 ==================== */

    public Map<String, Object> resolve(String tableKey) {
        Long userId = requireUser();
        List<ColumnMeta> permitted = permittedColumns(tableKey);
        List<SysViewPref> views = listViews(userId, tableKey);
        SysViewPref def = views.stream()
                .filter(v -> Integer.valueOf(1).equals(v.getIsDefault()))
                .findFirst().orElse(null);

        ViewConfig resolved;
        String source;
        if (def == null) {
            resolved = defaultConfig(permitted);
            source = "default";
        } else {
            resolved = mergeWithRegistry(parseConfig(def.getConfigJson()), permitted);
            source = "user";
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tableKey", tableKey);
        out.put("columns", permitted.stream().map(this::columnMap).toList());
        out.put("views", views.stream().map(this::viewMap).toList());
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("config", resolved);
        r.put("source", source);
        out.put("resolved", r);
        return out;
    }

    /* ==================== 写入 ==================== */

    /** 保存（或更新）个人默认视图，并置为当前生效 */
    public Map<String, Object> saveDefault(String tableKey, JsonNode config) {
        Long userId = requireUser();
        ViewConfig normalized = validateAndNormalize(tableKey, config);
        String json = writeJson(normalized);
        SysViewPref row = findOne(userId, tableKey, DEFAULT_VIEW_NAME);
        if (row == null) {
            row = new SysViewPref();
            row.setUserId(userId);
            row.setTableKey(tableKey);
            row.setName(DEFAULT_VIEW_NAME);
            row.setConfigJson(json);
            row.setIsDefault(1);
            try {
                mapper.insert(row);
            } catch (DuplicateKeyException e) {
                row = findOne(userId, tableKey, DEFAULT_VIEW_NAME);
                row.setConfigJson(json);
                row.setIsDefault(1);
                mapper.updateById(row);
            }
        } else {
            row.setConfigJson(json);
            row.setIsDefault(1);
            mapper.updateById(row);
        }
        unsetOtherDefaults(userId, tableKey, row.getId());
        return resolve(tableKey);
    }

    /** 另存为命名视图（不改变当前生效视图） */
    public Map<String, Object> createView(String tableKey, String name, JsonNode config) {
        Long userId = requireUser();
        String cleanName = validateName(name);
        ViewConfig normalized = validateAndNormalize(tableKey, config);
        Long count = mapper.selectCount(new LambdaQueryWrapper<SysViewPref>()
                .eq(SysViewPref::getUserId, userId).eq(SysViewPref::getTableKey, tableKey));
        if (count != null && count >= MAX_VIEWS_PER_TABLE) {
            throw new BizException(409, "视图数量已达上限（" + MAX_VIEWS_PER_TABLE + "），请先删除旧视图");
        }
        if (findOne(userId, tableKey, cleanName) != null) {
            throw new BizException(409, "同名视图已存在: " + cleanName);
        }
        SysViewPref row = new SysViewPref();
        row.setUserId(userId);
        row.setTableKey(tableKey);
        row.setName(cleanName);
        row.setConfigJson(writeJson(normalized));
        row.setIsDefault(0);
        try {
            mapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "同名视图已存在: " + cleanName);
        }
        return resolve(tableKey);
    }

    /** 更新命名视图（保留名行仅允许改配置） */
    public Map<String, Object> updateView(Long id, String name, JsonNode config) {
        SysViewPref row = requireOwned(id);
        boolean reserved = DEFAULT_VIEW_NAME.equals(row.getName());
        if (config != null && !config.isNull()) {
            row.setConfigJson(writeJson(validateAndNormalize(row.getTableKey(), config)));
        }
        if (!reserved && name != null && !name.isBlank()) {
            String cleanName = validateName(name);
            if (!cleanName.equals(row.getName())) {
                if (findOne(row.getUserId(), row.getTableKey(), cleanName) != null) {
                    throw new BizException(409, "同名视图已存在: " + cleanName);
                }
                row.setName(cleanName);
            }
        }
        mapper.updateById(row);
        return resolve(row.getTableKey());
    }

    public Map<String, Object> deleteView(Long id) {
        SysViewPref row = requireOwned(id);
        boolean wasDefault = Integer.valueOf(1).equals(row.getIsDefault());
        mapper.deleteById(id);
        if (wasDefault) {
            // 删除的是当前生效视图：若有个人「默认视图」则回退激活，否则回到系统默认
            SysViewPref def = findOne(row.getUserId(), row.getTableKey(), DEFAULT_VIEW_NAME);
            if (def != null && !def.getId().equals(id)) {
                def.setIsDefault(1);
                mapper.updateById(def);
            }
        }
        return resolve(row.getTableKey());
    }

    /** 设为当前生效视图 */
    public Map<String, Object> setDefault(Long id) {
        SysViewPref row = requireOwned(id);
        unsetOtherDefaults(row.getUserId(), row.getTableKey(), id);
        row.setIsDefault(1);
        mapper.updateById(row);
        return resolve(row.getTableKey());
    }

    /* ==================== 内部 ==================== */

    private Long requireUser() {
        Long userId = CurrentUser.id();
        if (userId == null) {
            throw new BizException(401, "未登录");
        }
        return userId;
    }

    /** 注册表原生列 + 用户自定义列（ext.xxx），按权限过滤 */
    private List<ColumnMeta> permittedColumns(String tableKey) {
        List<ColumnMeta> all = new ArrayList<>(registry.columnsOf(tableKey));
        all.addAll(customFieldService.columnMeta(tableKey));
        return all.stream()
                .filter(c -> c.permission() == null || permissionService.check(c.permission()))
                .toList();
    }

    private List<SysViewPref> listViews(Long userId, String tableKey) {
        return mapper.selectList(new LambdaQueryWrapper<SysViewPref>()
                .eq(SysViewPref::getUserId, userId)
                .eq(SysViewPref::getTableKey, tableKey)
                .orderByDesc(SysViewPref::getIsDefault)
                .orderByAsc(SysViewPref::getId));
    }

    private SysViewPref findOne(Long userId, String tableKey, String name) {
        return mapper.selectOne(new LambdaQueryWrapper<SysViewPref>()
                .eq(SysViewPref::getUserId, userId)
                .eq(SysViewPref::getTableKey, tableKey)
                .eq(SysViewPref::getName, name));
    }

    private SysViewPref requireOwned(Long id) {
        SysViewPref row = id == null ? null : mapper.selectById(id);
        if (row == null || !row.getUserId().equals(CurrentUser.id())) {
            throw new BizException(404, "视图不存在");
        }
        return row;
    }

    private void unsetOtherDefaults(Long userId, String tableKey, Long keepId) {
        mapper.update(null, new LambdaUpdateWrapper<SysViewPref>()
                .eq(SysViewPref::getUserId, userId)
                .eq(SysViewPref::getTableKey, tableKey)
                .ne(SysViewPref::getId, keepId)
                .set(SysViewPref::getIsDefault, 0));
    }

    private ViewConfig defaultConfig(List<ColumnMeta> permitted) {
        ViewConfig cfg = new ViewConfig();
        cfg.setColumns(permitted.stream().map(this::defaultPref).toList());
        return cfg;
    }

    private ColumnPref defaultPref(ColumnMeta meta) {
        return new ColumnPref(meta.key(), meta.visibleByDefault(), meta.width(), false);
    }

    /** 存库配置与注册表合并：丢弃未知列、补齐新列、兜底至少一列可见、宽度收敛 */
    private ViewConfig mergeWithRegistry(ViewConfig stored, List<ColumnMeta> permitted) {
        if (stored == null || stored.getColumns() == null || stored.getColumns().isEmpty()) {
            return defaultConfig(permitted);
        }
        Map<String, ColumnMeta> byKey = new LinkedHashMap<>();
        permitted.forEach(m -> byKey.put(m.key(), m));
        List<ColumnPref> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ColumnPref c : stored.getColumns()) {
            if (c == null || c.getKey() == null) {
                continue;
            }
            ColumnMeta meta = byKey.get(c.getKey());
            if (meta == null || !seen.add(c.getKey())) {
                continue;
            }
            out.add(normalizePref(c, meta));
        }
        for (ColumnMeta m : permitted) {
            if (seen.add(m.key())) {
                out.add(defaultPref(m));
            }
        }
        if (out.stream().noneMatch(p -> Boolean.TRUE.equals(p.getVisible()))) {
            out.get(0).setVisible(true);
        }
        ViewConfig cfg = new ViewConfig();
        cfg.setColumns(out);
        cfg.setDensity(DENSITIES.contains(stored.getDensity()) ? stored.getDensity() : "comfortable");
        Integer ps = stored.getPageSize();
        cfg.setPageSize(ps != null && ps >= MIN_PAGE_SIZE && ps <= MAX_PAGE_SIZE ? ps : 10);
        return cfg;
    }

    private ColumnPref normalizePref(ColumnPref c, ColumnMeta meta) {
        boolean visible = c.getVisible() == null ? meta.visibleByDefault() : c.getVisible();
        int width = c.getWidth() == null ? meta.width() : Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, c.getWidth()));
        return new ColumnPref(meta.key(), visible, width, Boolean.TRUE.equals(c.getPinned()));
    }

    /** 写入校验 + 规范化：列必须属于当前用户可见的注册表列，至少一列可见 */
    private ViewConfig validateAndNormalize(String tableKey, JsonNode config) {
        if (config == null || !config.isObject()) {
            throw new BizException(400, "config 必须是 JSON 对象");
        }
        ViewConfig cfg;
        try {
            cfg = MAPPER.treeToValue(config, ViewConfig.class);
        } catch (Exception e) {
            throw new BizException(400, "config 结构非法: " + e.getMessage());
        }
        if (cfg.getColumns() == null || cfg.getColumns().isEmpty()) {
            throw new BizException(400, "columns 不能为空");
        }
        if (cfg.getColumns().size() > MAX_COLUMNS) {
            throw new BizException(400, "columns 数量超限（>" + MAX_COLUMNS + "）");
        }
        Map<String, ColumnMeta> byKey = new LinkedHashMap<>();
        permittedColumns(tableKey).forEach(m -> byKey.put(m.key(), m));

        List<ColumnPref> normalized = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ColumnPref c : cfg.getColumns()) {
            if (c == null || c.getKey() == null || c.getKey().isBlank()) {
                throw new BizException(400, "列 key 不能为空");
            }
            ColumnMeta meta = byKey.get(c.getKey());
            if (meta == null) {
                throw new BizException(400, "未知列或无权访问: " + c.getKey());
            }
            if (!seen.add(c.getKey())) {
                throw new BizException(400, "列重复: " + c.getKey());
            }
            normalized.add(normalizePref(c, meta));
        }
        if (normalized.stream().noneMatch(p -> Boolean.TRUE.equals(p.getVisible()))) {
            throw new BizException(400, "至少保留一列可见");
        }
        String density = cfg.getDensity() == null ? "comfortable" : cfg.getDensity();
        if (!DENSITIES.contains(density)) {
            throw new BizException(400, "density 非法: " + density);
        }
        int pageSize = cfg.getPageSize() == null ? 10 : cfg.getPageSize();
        if (pageSize < MIN_PAGE_SIZE || pageSize > MAX_PAGE_SIZE) {
            throw new BizException(400, "pageSize 必须在 " + MIN_PAGE_SIZE + "–" + MAX_PAGE_SIZE + " 之间");
        }
        ViewConfig out = new ViewConfig();
        out.setColumns(normalized);
        out.setDensity(density);
        out.setPageSize(pageSize);
        return out;
    }

    private String validateName(String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) {
            throw new BizException(400, "视图名不能为空");
        }
        if (clean.length() > 30) {
            throw new BizException(400, "视图名最长 30 字");
        }
        if (DEFAULT_VIEW_NAME.equals(clean)) {
            throw new BizException(400, "「" + DEFAULT_VIEW_NAME + "」为保留名称");
        }
        return clean;
    }

    private ViewConfig parseConfig(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readValue(json, ViewConfig.class);
        } catch (Exception e) {
            return null;
        }
    }

    private String writeJson(ViewConfig cfg) {
        try {
            return MAPPER.writeValueAsString(cfg);
        } catch (Exception e) {
            throw new IllegalStateException("视图配置序列化失败", e);
        }
    }

    private Map<String, Object> columnMap(ColumnMeta c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", c.key());
        m.put("label", c.label());
        m.put("type", c.type());
        m.put("width", c.width());
        m.put("align", c.align());
        m.put("visibleByDefault", c.visibleByDefault());
        return m;
    }

    private Map<String, Object> viewMap(SysViewPref v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", v.getId());
        m.put("name", v.getName());
        m.put("isDefault", Integer.valueOf(1).equals(v.getIsDefault()));
        ViewConfig cfg = parseConfig(v.getConfigJson());
        m.put("config", cfg == null ? defaultSimpleConfig() : cfg);
        return m;
    }

    private ViewConfig defaultSimpleConfig() {
        ViewConfig cfg = new ViewConfig();
        cfg.setColumns(List.of());
        return cfg;
    }
}
