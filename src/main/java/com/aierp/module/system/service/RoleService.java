package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.system.dto.RoleReq;
import com.aierp.module.system.entity.SysRole;
import com.aierp.module.system.entity.SysRolePerm;
import com.aierp.module.system.entity.SysUserRole;
import com.aierp.module.system.mapper.SysRoleMapper;
import com.aierp.module.system.mapper.SysRolePermMapper;
import com.aierp.module.system.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RoleService {

    private final SysRoleMapper roleMapper;
    private final SysRolePermMapper rolePermMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final AuditService auditService;

    public RoleService(SysRoleMapper roleMapper, SysRolePermMapper rolePermMapper,
                       SysUserRoleMapper userRoleMapper, AuditService auditService) {
        this.roleMapper = roleMapper;
        this.rolePermMapper = rolePermMapper;
        this.userRoleMapper = userRoleMapper;
        this.auditService = auditService;
    }

    public List<Map<String, Object>> list() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .orderByAsc(SysRole::getId));
        List<SysRolePerm> perms = rolePermMapper.selectList(null);
        Map<Long, List<String>> permsByRole = perms.stream()
                .collect(Collectors.groupingBy(SysRolePerm::getRoleId,
                        Collectors.mapping(SysRolePerm::getPermCode, Collectors.toList())));
        return roles.stream().map(r -> Map.<String, Object>of(
                "id", r.getId(),
                "roleCode", r.getRoleCode(),
                "roleName", r.getRoleName(),
                "dataScope", r.getDataScope() == null ? 3 : r.getDataScope(),
                "status", r.getStatus() == null ? 1 : r.getStatus(),
                "remark", r.getRemark() == null ? "" : r.getRemark(),
                "permCodes", permsByRole.getOrDefault(r.getId(), List.of())
        )).collect(Collectors.toList());
    }

    @Transactional
    public Long save(RoleReq req) {
        boolean creating = req.getId() == null;
        SysRole exists = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, req.getRoleCode()));
        if (exists != null && (creating || !exists.getId().equals(req.getId()))) {
            throw new BizException(409, "角色编码已存在");
        }
        SysRole role;
        if (creating) {
            role = new SysRole();
            role.setRoleCode(req.getRoleCode());
        } else {
            role = roleMapper.selectById(req.getId());
            if (role == null) {
                throw new BizException(404, "角色不存在");
            }
            role.setRoleCode(req.getRoleCode());
        }
        role.setRoleName(req.getRoleName());
        role.setDataScope(req.getDataScope() == null ? 3 : req.getDataScope());
        role.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        role.setRemark(req.getRemark());
        if (creating) {
            roleMapper.insert(role);
        } else {
            roleMapper.updateById(role);
        }
        if (req.getPermCodes() != null) {
            updatePerms(role.getId(), req.getPermCodes());
        }
        auditService.record("system", creating ? "create" : "update", "sys_role", role.getId(),
                Map.of("roleCode", role.getRoleCode()));
        return role.getId();
    }

    @Transactional
    public void delete(Long id) {
        Long used = userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getRoleId, id));
        if (used != null && used > 0) {
            throw new BizException(409, "角色已分配给用户，禁止删除");
        }
        roleMapper.deleteById(id);
        rolePermMapper.delete(new LambdaQueryWrapper<SysRolePerm>().eq(SysRolePerm::getRoleId, id));
        auditService.record("system", "delete", "sys_role", id, null);
    }

    @Transactional
    public void updatePerms(Long roleId, List<String> permCodes) {
        rolePermMapper.delete(new LambdaQueryWrapper<SysRolePerm>().eq(SysRolePerm::getRoleId, roleId));
        for (String code : permCodes) {
            SysRolePerm perm = new SysRolePerm();
            perm.setRoleId(roleId);
            perm.setPermCode(code);
            rolePermMapper.insert(perm);
        }
        auditService.record("system", "update-perms", "sys_role", roleId,
                Map.of("permCount", permCodes.size()));
    }
}
