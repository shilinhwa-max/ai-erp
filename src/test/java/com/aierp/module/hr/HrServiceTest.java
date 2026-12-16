package com.aierp.module.hr;

import com.aierp.common.exception.BizException;
import com.aierp.module.hr.dto.EmployeeSaveReq;
import com.aierp.module.hr.dto.PayrollSaveReq;
import com.aierp.module.hr.entity.HrEmployeeEntity;
import com.aierp.module.hr.entity.HrPayrollEntity;
import com.aierp.module.hr.mapper.HrDepartmentMapper;
import com.aierp.module.hr.mapper.HrEmployeeMapper;
import com.aierp.module.hr.mapper.HrPayrollMapper;
import com.aierp.module.hr.service.HrEmployeeService;
import com.aierp.module.hr.service.HrPayrollService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** HR：工号唯一、工资生成去重、应发/实发计算与状态机 */
class HrServiceTest {

    private HrEmployeeMapper employeeMapper;
    private HrPayrollMapper payrollMapper;
    private HrEmployeeService employeeService;
    private HrPayrollService payrollService;

    @BeforeEach
    void setUp() {
        employeeMapper = Mockito.mock(HrEmployeeMapper.class);
        payrollMapper = Mockito.mock(HrPayrollMapper.class);
        HrDepartmentMapper deptMapper = Mockito.mock(HrDepartmentMapper.class);
        employeeService = new HrEmployeeService(employeeMapper, deptMapper, payrollMapper);
        payrollService = new HrPayrollService(payrollMapper, employeeMapper);
    }

    private EmployeeSaveReq empReq() {
        EmployeeSaveReq req = new EmployeeSaveReq();
        req.setEmpNo("E001");
        req.setName("张三");
        req.setBaseSalary(new BigDecimal("8000"));
        return req;
    }

    @Test
    @DisplayName("工号重复 → 400")
    void duplicateEmpNo() {
        when(employeeMapper.selectCount(any())).thenReturn(1L);
        BizException e = assertThrows(BizException.class, () -> employeeService.create(empReq()));
        assertEquals(400, e.getCode());
        verify(employeeMapper, never()).insert(any(HrEmployeeEntity.class));
    }

    @Test
    @DisplayName("有工资记录的员工不能删除")
    void deleteBlockedByPayroll() {
        HrEmployeeEntity emp = new HrEmployeeEntity();
        emp.setId(1L);
        when(employeeMapper.selectById(1L)).thenReturn(emp);
        when(payrollMapper.selectCount(any())).thenReturn(1L);
        BizException e = assertThrows(BizException.class, () -> employeeService.delete(1L));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("工资生成：仅为在职员工建草稿，已存在跳过")
    void generatePayroll() {
        HrEmployeeEntity e1 = new HrEmployeeEntity();
        e1.setId(1L);
        e1.setBaseSalary(new BigDecimal("8000"));
        HrEmployeeEntity e2 = new HrEmployeeEntity();
        e2.setId(2L);
        e2.setBaseSalary(new BigDecimal("6000"));
        when(employeeMapper.selectList(any())).thenReturn(List.of(e1, e2));
        // 第一个已存在、第二个新建
        when(payrollMapper.selectCount(any())).thenReturn(1L, 0L);

        Map<String, Object> result = payrollService.generate("2026-10");
        assertEquals(1, result.get("created"));
        assertEquals(1, result.get("skipped"));
        verify(payrollMapper).insert(any(HrPayrollEntity.class));
    }

    @Test
    @DisplayName("应发 = 基本 + 奖金；实发 = 应发 - 扣款 - 社保")
    void payrollCalculation() {
        HrPayrollEntity row = new HrPayrollEntity();
        row.setId(5L);
        row.setPeriod("2026-10");
        row.setEmpId(1L);
        row.setBaseSalary(new BigDecimal("8000"));
        row.setBonus(BigDecimal.ZERO);
        row.setDeduction(BigDecimal.ZERO);
        row.setSocialInsurance(BigDecimal.ZERO);
        row.setGrossPay(new BigDecimal("8000"));
        row.setNetPay(new BigDecimal("8000"));
        row.setStatus("draft");
        when(payrollMapper.selectById(5L)).thenReturn(row);

        PayrollSaveReq req = new PayrollSaveReq();
        req.setBonus(new BigDecimal("2000"));
        req.setDeduction(new BigDecimal("300"));
        req.setSocialInsurance(new BigDecimal("1200"));
        payrollService.update(5L, req);

        assertEquals(0, new BigDecimal("10000.00").compareTo(row.getGrossPay()));
        assertEquals(0, new BigDecimal("8500.00").compareTo(row.getNetPay()));
    }

    @Test
    @DisplayName("扣减超过应发 → 400")
    void negativeNetRejected() {
        HrPayrollEntity row = new HrPayrollEntity();
        row.setId(6L);
        row.setBaseSalary(new BigDecimal("1000"));
        row.setBonus(BigDecimal.ZERO);
        row.setDeduction(BigDecimal.ZERO);
        row.setSocialInsurance(BigDecimal.ZERO);
        row.setStatus("draft");
        when(payrollMapper.selectById(6L)).thenReturn(row);
        PayrollSaveReq req = new PayrollSaveReq();
        req.setDeduction(new BigDecimal("2000"));
        BizException e = assertThrows(BizException.class, () -> payrollService.update(6L, req));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("不能为负"));
    }

    @Test
    @DisplayName("工资状态机：草稿确认、确认后发放、重复确认 400")
    void payrollStatusFlow() {
        HrPayrollEntity row = new HrPayrollEntity();
        row.setId(7L);
        row.setStatus("draft");
        when(payrollMapper.selectById(7L)).thenReturn(row);
        payrollService.confirm(7L);
        assertEquals("confirmed", row.getStatus());
        payrollService.pay(7L);
        assertEquals("paid", row.getStatus());
        BizException e = assertThrows(BizException.class, () -> payrollService.confirm(7L));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("期间格式错误 → 400")
    void invalidPeriod() {
        BizException e = assertThrows(BizException.class, () -> payrollService.generate("2026/10"));
        assertEquals(400, e.getCode());
    }
}
