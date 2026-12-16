package com.aierp.module.hr.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.module.hr.dto.DepartmentSaveReq;
import com.aierp.module.hr.dto.EmployeeSaveReq;
import com.aierp.module.hr.dto.PayrollSaveReq;
import com.aierp.module.hr.entity.HrDepartmentEntity;
import com.aierp.module.hr.entity.HrEmployeeEntity;
import com.aierp.module.hr.entity.HrPayrollEntity;
import com.aierp.module.hr.service.HrDepartmentService;
import com.aierp.module.hr.service.HrEmployeeService;
import com.aierp.module.hr.service.HrPayrollService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Tag(name = "人力资源")
@RestController
@RequestMapping("/api/hr")
@PreAuthorize("@authz.check('hr:read')")
public class HrController {

    private final HrDepartmentService departmentService;
    private final HrEmployeeService employeeService;
    private final HrPayrollService payrollService;

    public HrController(HrDepartmentService departmentService, HrEmployeeService employeeService,
                        HrPayrollService payrollService) {
        this.departmentService = departmentService;
        this.employeeService = employeeService;
        this.payrollService = payrollService;
    }

    /* ---------------- 部门 ---------------- */

    @GetMapping("/department")
    public ApiResponse<List<HrDepartmentEntity>> departments() {
        return ApiResponse.ok(departmentService.list());
    }

    @PostMapping("/department")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Long> createDepartment(@Valid @RequestBody DepartmentSaveReq req) {
        return ApiResponse.ok(departmentService.create(req));
    }

    @PutMapping("/department/{id}")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Void> updateDepartment(@PathVariable Long id, @Valid @RequestBody DepartmentSaveReq req) {
        departmentService.update(id, req);
        return ApiResponse.ok();
    }

    @DeleteMapping("/department/{id}")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Void> deleteDepartment(@PathVariable Long id) {
        departmentService.delete(id);
        return ApiResponse.ok();
    }

    /* ---------------- 员工 ---------------- */

    @GetMapping("/employee")
    public ApiResponse<Page<HrEmployeeEntity>> employees(@RequestParam(defaultValue = "1") long page,
                                                         @RequestParam(defaultValue = "20") long size,
                                                         @RequestParam(required = false) String status,
                                                         @RequestParam(required = false) Long deptId,
                                                         @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(employeeService.page(page, size, status, deptId, keyword));
    }

    @GetMapping("/employee/{id}")
    public ApiResponse<HrEmployeeEntity> employee(@PathVariable Long id) {
        return ApiResponse.ok(employeeService.require(id));
    }

    @PostMapping("/employee")
    @Idempotent(operation = "hr.employee.create")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Long> createEmployee(@Valid @RequestBody EmployeeSaveReq req) {
        return ApiResponse.ok(employeeService.create(req));
    }

    @PutMapping("/employee/{id}")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Void> updateEmployee(@PathVariable Long id, @Valid @RequestBody EmployeeSaveReq req) {
        employeeService.update(id, req);
        return ApiResponse.ok();
    }

    @PostMapping("/employee/{id}/leave")
    @PreAuthorize("@authz.check('hr:approve')")
    public ApiResponse<Void> leave(@PathVariable Long id,
                                   @RequestParam(required = false)
                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        employeeService.leave(id, date);
        return ApiResponse.ok();
    }

    @DeleteMapping("/employee/{id}")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Void> deleteEmployee(@PathVariable Long id) {
        employeeService.delete(id);
        return ApiResponse.ok();
    }

    /* ---------------- 工资 ---------------- */

    @GetMapping("/payroll")
    public ApiResponse<Page<HrPayrollEntity>> payrolls(@RequestParam(defaultValue = "1") long page,
                                                       @RequestParam(defaultValue = "20") long size,
                                                       @RequestParam(required = false) String period,
                                                       @RequestParam(required = false) String status) {
        return ApiResponse.ok(payrollService.page(page, size, period, status));
    }

    @PostMapping("/payroll/generate")
    @Idempotent(operation = "hr.payroll.generate")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Map<String, Object>> generate(@RequestParam String period) {
        return ApiResponse.ok(payrollService.generate(period));
    }

    @GetMapping("/payroll/summary")
    public ApiResponse<Map<String, Object>> summary(@RequestParam String period) {
        return ApiResponse.ok(payrollService.summary(period));
    }

    @PutMapping("/payroll/{id}")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Void> updatePayroll(@PathVariable Long id, @Valid @RequestBody PayrollSaveReq req) {
        payrollService.update(id, req);
        return ApiResponse.ok();
    }

    @PostMapping("/payroll/{id}/confirm")
    @PreAuthorize("@authz.check('hr:approve')")
    public ApiResponse<Void> confirmPayroll(@PathVariable Long id) {
        payrollService.confirm(id);
        return ApiResponse.ok();
    }

    @PostMapping("/payroll/{id}/pay")
    @PreAuthorize("@authz.check('hr:approve')")
    public ApiResponse<Void> payPayroll(@PathVariable Long id) {
        payrollService.pay(id);
        return ApiResponse.ok();
    }

    @DeleteMapping("/payroll/{id}")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Void> deletePayroll(@PathVariable Long id) {
        payrollService.delete(id);
        return ApiResponse.ok();
    }
}
