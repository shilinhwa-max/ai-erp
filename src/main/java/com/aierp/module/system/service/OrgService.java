package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.system.dto.OrgReq;
import com.aierp.module.system.entity.SysOrg;
import com.aierp.module.system.entity.SysUser;
import com.aierp.module.system.mapper.SysOrgMapper;
import com.aierp.module.system.mapper.SysUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class OrgService {

    private final SysOrgMapper orgMapper;
    private final SysUserMapper userMapper;
    private final AuditService auditService;

    public OrgService(SysOrgMapper orgMapper, SysUserMapper userMapper, AuditService auditService) {
        this.orgMapper = orgMapper;
        this.userMapper = userMapper;
        this.auditService = auditService;
    }

    public List<OrgNode> tree() {
        List<SysOrg> all = orgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                .orderByAsc(SysOrg::getId));
        Map<Long, List<SysOrg>> children = all.stream()
                .filter(o -> o.getParentId() != null)
                .collect(Collectors.groupingBy(SysOrg::getParentId));
        List<OrgNode> roots = new ArrayList<>();
        for (SysOrg org : all) {
            if (org.getParentId() == null) {
                roots.add(toNode(org, children));
            }
        }
        // 兜底：父节点被删导致的孤儿节点挂到根
        for (SysOrg org : all) {
            if (org.getParentId() != null && all.stream().noneMatch(o -> o.getId().equals(org.getParentId()))) {
                roots.add(toNode(org, children));
            }
        }
        return roots;
    }

    private OrgNode toNode(SysOrg org, Map<Long, List<SysOrg>> children) {
        OrgNode node = new OrgNode();
        node.id = org.getId();
        node.parentId = org.getParentId();
        node.orgCode = org.getOrgCode();
        node.orgName = org.getOrgName();
        node.orgType = org.getOrgType();
        node.status = org.getStatus();
        node.children = children.getOrDefault(org.getId(), List.of()).stream()
                .map(c -> toNode(c, children)).collect(Collectors.toList());
        return node;
    }

    @Transactional
    public Long save(OrgReq req) {
        boolean creating = req.getId() == null;
        SysOrg exists = orgMapper.selectOne(new LambdaQueryWrapper<SysOrg>()
                .eq(SysOrg::getOrgCode, req.getOrgCode()));
        if (exists != null && (creating || !exists.getId().equals(req.getId()))) {
            throw new BizException(409, "组织编码已存在");
        }
        SysOrg org;
        if (creating) {
            org = new SysOrg();
        } else {
            org = orgMapper.selectById(req.getId());
            if (org == null) {
                throw new BizException(404, "组织不存在");
            }
        }
        org.setParentId(req.getParentId());
        org.setOrgCode(req.getOrgCode());
        org.setOrgName(req.getOrgName());
        org.setOrgType(req.getOrgType() == null ? 2 : req.getOrgType());
        org.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        if (creating) {
            orgMapper.insert(org);
        } else {
            orgMapper.updateById(org);
        }
        refreshPath(org);
        auditService.record("system", creating ? "create" : "update", "sys_org", org.getId(),
                Map.of("orgName", org.getOrgName()));
        return org.getId();
    }

    private void refreshPath(SysOrg org) {
        if (org.getParentId() == null) {
            org.setPath("/" + org.getId());
        } else {
            SysOrg parent = orgMapper.selectById(org.getParentId());
            org.setPath((parent == null || parent.getPath() == null ? "" : parent.getPath())
                    + "/" + org.getId());
        }
        orgMapper.updateById(org);
    }

    @Transactional
    public void delete(Long id) {
        Long children = orgMapper.selectCount(new LambdaQueryWrapper<SysOrg>()
                .eq(SysOrg::getParentId, id));
        if (children != null && children > 0) {
            throw new BizException(409, "存在下级组织，禁止删除");
        }
        Long users = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getOrgId, id).or().eq(SysUser::getDeptId, id));
        if (users != null && users > 0) {
            throw new BizException(409, "组织下存在用户，禁止删除");
        }
        orgMapper.deleteById(id);
        auditService.record("system", "delete", "sys_org", id, null);
    }

    public static class OrgNode {
        public Long id;
        public Long parentId;
        public String orgCode;
        public String orgName;
        public Integer orgType;
        public Integer status;
        public List<OrgNode> children;
    }
}
