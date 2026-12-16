package com.aierp.module.hr.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.hr.dto.EmployeeSaveReq;
import com.aierp.module.hr.entity.HrDepartmentEntity;
import com.aierp.module.hr.entity.HrEmployeeEntity;
import com.aierp.module.hr.entity.HrPayrollEntity;
import com.aierp.module.hr.mapper.HrDepartmentMapper;
import com.aierp.module.hr.mapper.HrEmployeeMapper;
import com.aierp.module.hr.mapper.HrPayrollMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 员工档案：入职、离职（status=left）、薪资标准维护 */
@Service
public class HrEmployeeService {

    private final HrEmployeeMapper employeeMapper;
    private final HrDepartmentMapper deptMapper;
    private final HrPayrollMapper payrollMapper;

    public HrEmployeeService(HrEmployeeMapper employeeMapper, HrDepartmentMapper deptMapper,
                             HrPayrollMapper payrollMapper) {
        this.employeeMapper = employeeMapper;
        this.deptMapper = deptMapper;
        this.payrollMapper = payrollMapper;
    }

    public Page<HrEmployeeEntity> page(long page, long size, String status, Long deptId, String keyword) {
        return employeeMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<HrEmployeeEntity>()
                        .eq(status != null && !status.isBlank(), HrEmployeeEntity::getStatus, status)
                        .eq(deptId != null, HrEmployeeEntity::getDeptId, deptId)
                        .and(keyword != null && !keyword.isBlank(), w -> w
                                .like(HrEmployeeEntity::getName, keyword)
                                .or().like(HrEmployeeEntity::getEmpNo, keyword))
                        .orderByDesc(HrEmployeeEntity::getId));
    }

    public HrEmployeeEntity require(Long id) {
        HrEmployeeEntity emp = employeeMapper.selectById(id);
        if (emp == null) {
            throw new BizException(404, "员工不存在");
        }
        return emp;
    }

    @Transactional
    public Long create(EmployeeSaveReq req) {
        Long dup = employeeMapper.selectCount(new LambdaQueryWrapper<HrEmployeeEntity>()
                .eq(HrEmployeeEntity::getEmpNo, req.getEmpNo().trim()));
        if (dup != null && dup > 0) {
            throw new BizException(400, "工号已存在：" + req.getEmpNo());
        }
        if (req.getDeptId() != null) {
            HrDepartmentEntity dept = deptMapper.selectById(req.getDeptId());
            if (dept == null) {
                throw new BizException(404, "部门不存在");
            }
        }
        HrEmployeeEntity emp = new HrEmployeeEntity();
        apply(emp, req);
        emp.setStatus("active");
        employeeMapper.insert(emp);
        return emp.getId();
    }

    @Transactional
    public void update(Long id, EmployeeSaveReq req) {
        HrEmployeeEntity emp = require(id);
        Long dup = employeeMapper.selectCount(new LambdaQueryWrapper<HrEmployeeEntity>()
                .eq(HrEmployeeEntity::getEmpNo, req.getEmpNo().trim())
                .ne(HrEmployeeEntity::getId, id));
        if (dup != null && dup > 0) {
            throw new BizException(400, "工号已存在：" + req.getEmpNo());
        }
        apply(emp, req);
        employeeMapper.updateById(emp);
    }

    /** 离职：置 left 并记录离职日期 */
    @Transactional
    public void leave(Long id, LocalDate leaveDate) {
        HrEmployeeEntity emp = require(id);
        if ("left".equals(emp.getStatus())) {
            throw new BizException(400, "员工已离职");
        }
        emp.setStatus("left");
        emp.setLeaveDate(leaveDate == null ? LocalDate.now() : leaveDate);
        employeeMapper.updateById(emp);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        Long payrolls = payrollMapper.selectCount(new LambdaQueryWrapper<HrPayrollEntity>()
                .eq(HrPayrollEntity::getEmpId, id));
        if (payrolls != null && payrolls > 0) {
            throw new BizException(400, "该员工已有工资记录，不能删除，请改为离职");
        }
        employeeMapper.deleteById(id);
    }

    private void apply(HrEmployeeEntity emp, EmployeeSaveReq req) {
        emp.setEmpNo(req.getEmpNo().trim());
        emp.setName(req.getName().trim());
        emp.setGender(req.getGender());
        emp.setDeptId(req.getDeptId());
        emp.setPosition(req.getPosition());
        emp.setHireDate(req.getHireDate());
        emp.setLeaveDate(req.getLeaveDate());
        emp.setPhone(req.getPhone());
        emp.setEmail(req.getEmail());
        emp.setBaseSalary(req.getBaseSalary() == null ? BigDecimal.ZERO : req.getBaseSalary());
        emp.setRemark(req.getRemark());
    }
}
