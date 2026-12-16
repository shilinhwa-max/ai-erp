package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.system.dto.NavOrderReq;
import com.aierp.module.system.entity.SysModule;
import com.aierp.module.system.entity.SysModuleGroup;
import com.aierp.module.system.entity.SysNavPref;
import com.aierp.module.system.mapper.SysModuleGroupMapper;
import com.aierp.module.system.mapper.SysModuleMapper;
import com.aierp.module.system.mapper.SysNavPrefMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 用户级导航排版：分组与模块的排序、隐藏。
 * <p>
 * 排序语义：模块 sort_no 在「同一分组内」递增；前端提交的完整模块顺序会被拆回各自分组重新编号，
 * 因此即使用户跨分组拖拽（前端实际限制在同组内）也不会出现同组序号冲突。
 */
@Service
public class NavPrefService {

    private final SysNavPrefMapper prefMapper;
    private final SysModuleMapper moduleMapper;
    private final SysModuleGroupMapper groupMapper;

    public NavPrefService(SysNavPrefMapper prefMapper, SysModuleMapper moduleMapper,
                          SysModuleGroupMapper groupMapper) {
        this.prefMapper = prefMapper;
        this.moduleMapper = moduleMapper;
        this.groupMapper = groupMapper;
    }

    public Map<String, Object> get() {
        Long uid = requireUser();
        List<SysNavPref> rows = prefMapper.selectList(new LambdaQueryWrapper<SysNavPref>()
                .eq(SysNavPref::getUserId, uid));
        List<Map<String, Object>> groups = new ArrayList<>();
        List<Map<String, Object>> modules = new ArrayList<>();
        for (SysNavPref p : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", p.getItemCode());
            m.put("sortNo", p.getSortNo());
            m.put("hidden", p.getIsHidden() != null && p.getIsHidden() == 1);
            if ("group".equals(p.getItemType())) {
                groups.add(m);
            } else {
                modules.add(m);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("groups", groups);
        out.put("modules", modules);
        out.put("count", rows.size());
        return out;
    }

    @Transactional
    public Map<String, Object> save(NavOrderReq req) {
        Long uid = requireUser();
        if (req == null) {
            throw new BizException(400, "请求为空");
        }
        if (req.getGroups() != null) {
            saveGroupOrder(uid, req.getGroups());
        }
        if (req.getModules() != null) {
            saveModuleOrder(uid, req.getModules());
        }
        if (req.getHidden() != null) {
            saveHidden(uid, req.getHidden());
        }
        return get();
    }

    /** 恢复默认：清空该用户全部导航偏好 */
    @Transactional
    public Map<String, Object> reset() {
        Long uid = requireUser();
        prefMapper.delete(new LambdaQueryWrapper<SysNavPref>().eq(SysNavPref::getUserId, uid));
        return get();
    }

    private void saveGroupOrder(Long uid, List<String> codes) {
        int i = 0;
        for (String code : codes) {
            if (code == null || code.isBlank()) {
                continue;
            }
            i++;
            SysModuleGroup g = groupMapper.selectOne(new LambdaQueryWrapper<SysModuleGroup>()
                    .eq(SysModuleGroup::getGroupCode, code));
            if (g == null) {
                continue;
            }
            upsert(uid, "group", code, i * 10, null);
        }
    }

    private void saveModuleOrder(Long uid, List<String> codes) {
        Map<String, Integer> counter = new HashMap<>();
        Map<String, SysModule> cache = new HashMap<>();
        for (String code : codes) {
            if (code == null || code.isBlank()) {
                continue;
            }
            SysModule m = cache.computeIfAbsent(code, c -> moduleMapper.selectOne(
                    new LambdaQueryWrapper<SysModule>().eq(SysModule::getModuleCode, c)));
            if (m == null) {
                continue;
            }
            int seq = counter.merge(m.getGroupCode(), 1, Integer::sum);
            upsert(uid, "module", code, seq * 10, null);
        }
    }

    private void saveHidden(Long uid, List<String> hidden) {
        Set<String> set = new HashSet<>();
        for (String c : hidden) {
            if (c != null && !c.isBlank()) {
                set.add(c.trim());
            }
        }
        List<SysNavPref> rows = prefMapper.selectList(new LambdaQueryWrapper<SysNavPref>()
                .eq(SysNavPref::getUserId, uid).eq(SysNavPref::getItemType, "module"));
        Set<String> existing = new HashSet<>();
        for (SysNavPref p : rows) {
            existing.add(p.getItemCode());
            prefMapper.update(null, new LambdaUpdateWrapper<SysNavPref>()
                    .eq(SysNavPref::getId, p.getId())
                    .set(SysNavPref::getIsHidden, set.contains(p.getItemCode()) ? 1 : 0));
        }
        for (String code : set) {
            if (!existing.contains(code)) {
                upsert(uid, "module", code, 0, 1);
            }
        }
    }

    private void upsert(Long uid, String type, String code, int sortNo, Integer hidden) {
        SysNavPref p = prefMapper.selectOne(new LambdaQueryWrapper<SysNavPref>()
                .eq(SysNavPref::getUserId, uid)
                .eq(SysNavPref::getItemType, type)
                .eq(SysNavPref::getItemCode, code));
        if (p == null) {
            p = new SysNavPref();
            p.setUserId(uid);
            p.setItemType(type);
            p.setItemCode(code);
            p.setSortNo(sortNo);
            p.setIsHidden(hidden == null ? 0 : hidden);
            prefMapper.insert(p);
        } else {
            p.setSortNo(sortNo);
            if (hidden != null) {
                p.setIsHidden(hidden);
            }
            prefMapper.updateById(p);
        }
    }

    private Long requireUser() {
        Long uid = CurrentUser.id();
        if (uid == null) {
            throw new BizException(401, "未登录");
        }
        return uid;
    }
}
