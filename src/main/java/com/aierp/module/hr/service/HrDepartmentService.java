package com.aierp.module.hr.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.hr.dto.DepartmentSaveReq;
import com.aierp.module.hr.entity.HrDepartmentEntity;
import com.aierp.module.hr.entity.HrEmployeeEntity;
import com.aierp.module.hr.mapper.HrDepartmentMapper;
import com.aierp.module.hr.mapper.HrEmployeeMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 部门：树形维护，删除前校验子部门与在职员工 */
@Service
public class HrDepartmentService {

    private final HrDepartmentMapper deptMapper;
    private final HrEmployeeMapper employeeMapper;

    public HrDepartmentService(HrDepartmentMapper deptMapper, HrEmployeeMapper employeeMapper) {
        this.deptMapper = deptMapper;
        this.employeeMapper = employeeMapper;
    }

    public List<HrDepartmentEntity> list() {
        return deptMapper.selectList(new LambdaQueryWrapper<HrDepartmentEntity>()
                .orderByAsc(HrDepartmentEntity::getParentId)
                .orderByAsc(HrDepartmentEntity::getDeptCode));
    }

    public HrDepartmentEntity require(Long id) {
        HrDepartmentEntity dept = deptMapper.selectById(id);
        if (dept == null) {
            throw new BizException(404, "部门不存在");
        }
        return dept;
    }

    @Transactional
    public Long create(DepartmentSaveReq req) {
        Long dup = deptMapper.selectCount(new LambdaQueryWrapper<HrDepartmentEntity>()
                .eq(HrDepartmentEntity::getDeptCode, req.getDeptCode().trim()));
        if (dup != null && dup > 0) {
            throw new BizException(400, "部门编码已存在：" + req.getDeptCode());
        }
        if (req.getParentId() != null) {
            require(req.getParentId());
        }
        HrDepartmentEntity dept = new HrDepartmentEntity();
        dept.setDeptCode(req.getDeptCode().trim());
        dept.setName(req.getName().trim());
        dept.setParentId(req.getParentId());
        dept.setManagerId(req.getManagerId());
        dept.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        dept.setRemark(req.getRemark());
        deptMapper.insert(dept);
        return dept.getId();
    }

    @Transactional
    public void update(Long id, DepartmentSaveReq req) {
        HrDepartmentEntity dept = require(id);
        if (id.equals(req.getParentId())) {
            throw new BizException(400, "上级部门不能是自己");
        }
        Long dup = deptMapper.selectCount(new LambdaQueryWrapper<HrDepartmentEntity>()
                .eq(HrDepartmentEntity::getDeptCode, req.getDeptCode().trim())
                .ne(HrDepartmentEntity::getId, id));
        if (dup != null && dup > 0) {
            throw new BizException(400, "部门编码已存在：" + req.getDeptCode());
        }
        dept.setDeptCode(req.getDeptCode().trim());
        dept.setName(req.getName().trim());
        dept.setParentId(req.getParentId());
        dept.setManagerId(req.getManagerId());
        dept.setStatus(req.getStatus() == null ? dept.getStatus() : req.getStatus());
        dept.setRemark(req.getRemark());
        deptMapper.updateById(dept);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        Long children = deptMapper.selectCount(new LambdaQueryWrapper<HrDepartmentEntity>()
                .eq(HrDepartmentEntity::getParentId, id));
        if (children != null && children > 0) {
            throw new BizException(400, "存在子部门，不能删除");
        }
        Long employees = employeeMapper.selectCount(new LambdaQueryWrapper<HrEmployeeEntity>()
                .eq(HrEmployeeEntity::getDeptId, id)
                .eq(HrEmployeeEntity::getStatus, "active"));
        if (employees != null && employees > 0) {
            throw new BizException(400, "部门下仍有在职员工，不能删除");
        }
        deptMapper.deleteById(id);
    }
}
