package com.aierp.module.hr.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.hr.dto.PayrollSaveReq;
import com.aierp.module.hr.entity.HrEmployeeEntity;
import com.aierp.module.hr.entity.HrPayrollEntity;
import com.aierp.module.hr.mapper.HrEmployeeMapper;
import com.aierp.module.hr.mapper.HrPayrollMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 月度工资表：按期间批量生成草稿（在职员工）→ 调整 → 确认 → 发放。
 * 应发 = 基本工资 + 奖金；实发 = 应发 - 扣款 - 社保公积金。
 */
@Service
public class HrPayrollService {

    private final HrPayrollMapper payrollMapper;
    private final HrEmployeeMapper employeeMapper;

    public HrPayrollService(HrPayrollMapper payrollMapper, HrEmployeeMapper employeeMapper) {
        this.payrollMapper = payrollMapper;
        this.employeeMapper = employeeMapper;
    }

    public Page<HrPayrollEntity> page(long page, long size, String period, String status) {
        return payrollMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<HrPayrollEntity>()
                        .eq(period != null && !period.isBlank(), HrPayrollEntity::getPeriod, period)
                        .eq(status != null && !status.isBlank(), HrPayrollEntity::getStatus, status)
                        .orderByDesc(HrPayrollEntity::getPeriod)
                        .orderByAsc(HrPayrollEntity::getEmpId));
    }

    public HrPayrollEntity require(Long id) {
        HrPayrollEntity row = payrollMapper.selectById(id);
        if (row == null) {
            throw new BizException(404, "工资记录不存在");
        }
        return row;
    }

    /** 按期间生成草稿：跳过已存在的（期间+员工），仅在职员工 */
    @Transactional
    public Map<String, Object> generate(String period) {
        String p = normalizePeriod(period);
        List<HrEmployeeEntity> employees = employeeMapper.selectList(
                new LambdaQueryWrapper<HrEmployeeEntity>().eq(HrEmployeeEntity::getStatus, "active"));
        int created = 0;
        int skipped = 0;
        for (HrEmployeeEntity emp : employees) {
            Long exists = payrollMapper.selectCount(new LambdaQueryWrapper<HrPayrollEntity>()
                    .eq(HrPayrollEntity::getPeriod, p)
                    .eq(HrPayrollEntity::getEmpId, emp.getId()));
            if (exists != null && exists > 0) {
                skipped++;
                continue;
            }
            HrPayrollEntity row = new HrPayrollEntity();
            row.setPeriod(p);
            row.setEmpId(emp.getId());
            row.setBaseSalary(emp.getBaseSalary() == null ? BigDecimal.ZERO : emp.getBaseSalary());
            row.setBonus(BigDecimal.ZERO);
            row.setDeduction(BigDecimal.ZERO);
            row.setSocialInsurance(BigDecimal.ZERO);
            row.setStatus("draft");
            recalc(row);
            payrollMapper.insert(row);
            created++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", p);
        result.put("created", created);
        result.put("skipped", skipped);
        return result;
    }

    @Transactional
    public void update(Long id, PayrollSaveReq req) {
        HrPayrollEntity row = require(id);
        if (!"draft".equals(row.getStatus())) {
            throw new BizException(400, "仅草稿工资可修改");
        }
        row.setBonus(req.getBonus() == null ? BigDecimal.ZERO : req.getBonus());
        row.setDeduction(req.getDeduction() == null ? BigDecimal.ZERO : req.getDeduction());
        row.setSocialInsurance(req.getSocialInsurance() == null ? BigDecimal.ZERO : req.getSocialInsurance());
        row.setRemark(req.getRemark());
        recalc(row);
        payrollMapper.updateById(row);
    }

    /** 确认：draft → confirmed（确认后不可改） */
    @Transactional
    public void confirm(Long id) {
        HrPayrollEntity row = require(id);
        if (!"draft".equals(row.getStatus())) {
            throw new BizException(400, "仅草稿工资可确认");
        }
        row.setStatus("confirmed");
        payrollMapper.updateById(row);
    }

    /** 发放：confirmed → paid */
    @Transactional
    public void pay(Long id) {
        HrPayrollEntity row = require(id);
        if (!"confirmed".equals(row.getStatus())) {
            throw new BizException(400, "仅已确认工资可发放");
        }
        row.setStatus("paid");
        payrollMapper.updateById(row);
    }

    @Transactional
    public void delete(Long id) {
        HrPayrollEntity row = require(id);
        if (!"draft".equals(row.getStatus())) {
            throw new BizException(400, "仅草稿工资可删除");
        }
        payrollMapper.deleteById(id);
    }

    /** 期间汇总 */
    public Map<String, Object> summary(String period) {
        String p = normalizePeriod(period);
        List<HrPayrollEntity> rows = payrollMapper.selectList(new LambdaQueryWrapper<HrPayrollEntity>()
                .eq(HrPayrollEntity::getPeriod, p));
        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal social = BigDecimal.ZERO;
        for (HrPayrollEntity row : rows) {
            gross = gross.add(row.getGrossPay());
            net = net.add(row.getNetPay());
            social = social.add(row.getSocialInsurance());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", p);
        result.put("headcount", rows.size());
        result.put("grossPay", gross.setScale(2, RoundingMode.HALF_UP));
        result.put("netPay", net.setScale(2, RoundingMode.HALF_UP));
        result.put("socialInsurance", social.setScale(2, RoundingMode.HALF_UP));
        return result;
    }

    private void recalc(HrPayrollEntity row) {
        BigDecimal gross = row.getBaseSalary().add(row.getBonus()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal net = gross.subtract(row.getDeduction()).subtract(row.getSocialInsurance())
                .setScale(2, RoundingMode.HALF_UP);
        if (net.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(400, "实发工资不能为负：应发 " + gross + "，扣减 " + row.getDeduction()
                    .add(row.getSocialInsurance()));
        }
        row.setGrossPay(gross);
        row.setNetPay(net);
    }

    private String normalizePeriod(String period) {
        if (period == null || period.isBlank()) {
            throw new BizException(400, "工资期间不能为空（YYYY-MM）");
        }
        try {
            return YearMonth.parse(period.trim()).toString();
        } catch (Exception e) {
            throw new BizException(400, "工资期间格式错误，应为 YYYY-MM：" + period);
        }
    }
}
