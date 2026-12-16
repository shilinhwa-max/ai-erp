package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.system.dto.UserSaveReq;
import com.aierp.module.system.dto.UserVO;
import com.aierp.module.system.entity.SysOrg;
import com.aierp.module.system.entity.SysUser;
import com.aierp.module.system.entity.SysUserRole;
import com.aierp.module.system.mapper.SysOrgMapper;
import com.aierp.module.system.mapper.SysUserMapper;
import com.aierp.module.system.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class UserService {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysOrgMapper orgMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final AuditService auditService;

    public UserService(SysUserMapper userMapper, SysUserRoleMapper userRoleMapper,
                       SysOrgMapper orgMapper, PasswordEncoder passwordEncoder,
                       AuthService authService, AuditService auditService) {
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
        this.orgMapper = orgMapper;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
        this.auditService = auditService;
    }

    public Page<UserVO> list(long page, long size, String keyword, Integer status) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .eq(status != null, SysUser::getStatus, status)
                .and(StringUtils.hasText(keyword), w -> w
                        .like(SysUser::getUsername, keyword)
                        .or().like(SysUser::getRealName, keyword)
                        .or().like(SysUser::getPhone, keyword))
                .orderByDesc(SysUser::getId);
        Page<SysUser> result = userMapper.selectPage(new Page<>(page, size), wrapper);

        List<Long> userIds = result.getRecords().stream().map(SysUser::getId).toList();
        Map<Long, List<String>> rolesByUser = authService.roleCodesByUserIds(userIds);
        Map<Long, String> orgNames = orgNames();

        Page<UserVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(result.getRecords().stream().map(u -> {
            UserVO vo = new UserVO();
            vo.setId(u.getId());
            vo.setUsername(u.getUsername());
            vo.setRealName(u.getRealName());
            vo.setOrgId(u.getOrgId());
            vo.setOrgName(u.getOrgId() == null ? null : orgNames.get(u.getOrgId()));
            vo.setDeptId(u.getDeptId());
            vo.setPhone(u.getPhone());
            vo.setEmail(u.getEmail());
            vo.setStatus(u.getStatus());
            vo.setRoles(rolesByUser.getOrDefault(u.getId(), List.of()));
            vo.setCreateTime(u.getCreateTime());
            return vo;
        }).toList());
        return voPage;
    }

    @Transactional
    public Long save(UserSaveReq req) {
        Long currentId = CurrentUser.id();
        boolean creating = req.getId() == null;

        SysUser exists = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, req.getUsername()));
        if (exists != null && (creating || !exists.getId().equals(req.getId()))) {
            throw new BizException(409, "用户名已存在");
        }

        SysUser entity;
        if (creating) {
            if (!StringUtils.hasText(req.getPassword())) {
                throw new BizException("新建用户必须设置密码");
            }
            entity = new SysUser();
            entity.setUsername(req.getUsername());
            entity.setPasswordHash(passwordEncoder.encode(req.getPassword()));
            entity.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        } else {
            entity = userMapper.selectById(req.getId());
            if (entity == null) {
                throw new BizException(404, "用户不存在");
            }
            if (currentId.equals(entity.getId()) && req.getStatus() != null && req.getStatus() == 0) {
                throw new BizException("不能停用自己的账号");
            }
            entity.setUsername(req.getUsername());
            entity.setStatus(req.getStatus());
            if (StringUtils.hasText(req.getPassword())) {
                entity.setPasswordHash(passwordEncoder.encode(req.getPassword()));
            }
        }
        entity.setRealName(req.getRealName());
        entity.setOrgId(req.getOrgId());
        entity.setDeptId(req.getDeptId());
        entity.setPhone(req.getPhone());
        entity.setEmail(req.getEmail());

        if (creating) {
            userMapper.insert(entity);
        } else {
            userMapper.updateById(entity);
        }

        if (req.getRoleIds() != null) {
            userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, entity.getId()));
            for (Long roleId : req.getRoleIds()) {
                SysUserRole link = new SysUserRole();
                link.setUserId(entity.getId());
                link.setRoleId(roleId);
                userRoleMapper.insert(link);
            }
        }

        auditService.record("system", creating ? "create" : "update", "sys_user", entity.getId(),
                Map.of("username", entity.getUsername(), "realName", nullToEmpty(entity.getRealName())));
        return entity.getId();
    }

    @Transactional
    public void delete(Long id) {
        if (CurrentUser.id().equals(id)) {
            throw new BizException("不能删除自己的账号");
        }
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        userMapper.deleteById(id);
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, id));
        auditService.record("system", "delete", "sys_user", id, Map.of("username", user.getUsername()));
    }

    @Transactional
    public void resetPassword(com.aierp.module.system.dto.ResetPwdReq req) {
        SysUser user = userMapper.selectById(req.getUserId());
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        userMapper.updateById(user);
        auditService.record("system", "reset-password", "sys_user", user.getId(), null);
    }

    private Map<Long, String> orgNames() {
        return orgMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysOrg::getId, SysOrg::getOrgName, (a, b) -> a));
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
