package com.aierp.module.hr.controller;

import com.aierp.common.web.BaseHrLedgerController;
import com.aierp.module.hr.entity.HrAttendanceEntity;
import com.aierp.module.hr.mapper.HrAttendanceMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "考勤记录")
@RestController
@RequestMapping("/api/hr/attendance")
public class HrAttendanceController extends BaseHrLedgerController<HrAttendanceEntity> {

    private final HrAttendanceMapper baseMapper;

    public HrAttendanceController(HrAttendanceMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<HrAttendanceEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"period", "remark"};
    }
}
