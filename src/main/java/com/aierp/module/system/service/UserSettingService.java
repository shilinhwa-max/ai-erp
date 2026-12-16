package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.system.dto.UserSettingReq;
import com.aierp.module.system.entity.SysUserSetting;
import com.aierp.module.system.mapper.SysUserSettingMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户界面设置（主题 / 密度 / 强调色）：登录用户各自保存，切换即时生效。
 */
@Service
public class UserSettingService {

    private static final int MAX_VALUE_LEN = 500;

    private final SysUserSettingMapper mapper;

    public UserSettingService(SysUserSettingMapper mapper) {
        this.mapper = mapper;
    }

    public Map<String, Object> all() {
        Long uid = requireUser();
        List<SysUserSetting> rows = mapper.selectList(new LambdaQueryWrapper<SysUserSetting>()
                .eq(SysUserSetting::getUserId, uid));
        Map<String, String> values = new LinkedHashMap<>();
        for (SysUserSetting s : rows) {
            values.put(s.getSettingKey(), s.getSettingValue());
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("userId", uid);
        out.put("values", values);
        return out;
    }

    @Transactional
    public Map<String, Object> save(UserSettingReq req) {
        Long uid = requireUser();
        String key = req.getKey() == null ? "" : req.getKey().trim();
        if (key.isEmpty() || key.length() > 64) {
            throw new BizException(400, "设置项不合法");
        }
        String value = req.getValue() == null ? "" : req.getValue().trim();
        if (value.length() > MAX_VALUE_LEN) {
            throw new BizException(400, "设置值过长");
        }
        SysUserSetting row = mapper.selectOne(new LambdaQueryWrapper<SysUserSetting>()
                .eq(SysUserSetting::getUserId, uid)
                .eq(SysUserSetting::getSettingKey, key));
        if (row == null) {
            row = new SysUserSetting();
            row.setUserId(uid);
            row.setSettingKey(key);
            row.setSettingValue(value);
            mapper.insert(row);
        } else {
            row.setSettingValue(value);
            mapper.updateById(row);
        }
        return all();
    }

    private Long requireUser() {
        Long uid = CurrentUser.id();
        if (uid == null) {
            throw new BizException(401, "未登录");
        }
        return uid;
    }
}
