package com.aierp.module.approval;

import com.aierp.common.exception.BizException;
import com.aierp.module.approval.dto.ProcessSaveReq;
import com.aierp.module.approval.entity.ApprovalInstanceEntity;
import com.aierp.module.approval.entity.ApprovalTaskEntity;
import com.aierp.module.approval.service.ApprovalService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Sql(scripts = "/sql/clean-approval.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class ApprovalServiceTest {

    @Autowired
    ApprovalService service;

    @Test
    void createProcessAndStart() {
        var p = service.createProcess(new ProcessSaveReq(
                "TEST_PO", "测试审批", "pur_order",
                List.of(new ProcessSaveReq.StepDef(1, "主管审批", "role", "ADMIN", null, "serial"),
                        new ProcessSaveReq.StepDef(2, "财务审批", "role", "ADMIN", null, "serial"))));
        assertNotNull(p.getId());

        var inst = service.start("TEST_PO", "pur_order", 1L, 1L);
        assertEquals("pending", inst.getStatus());
        assertEquals(1, inst.getCurrentStepNo());

        var tasks = service.tasks(inst.getId());
        assertEquals(1, tasks.size());
        assertEquals("pending", tasks.get(0).getStatus());
    }

    @Test
    void approveThroughAllSteps() {
        service.createProcess(new ProcessSaveReq(
                "TEST_PO2", "测试审批2", "pur_order",
                List.of(new ProcessSaveReq.StepDef(1, "审批1", "role", "ADMIN", null, "serial"),
                        new ProcessSaveReq.StepDef(2, "审批2", "role", "ADMIN", null, "serial"))));

        var inst = service.start("TEST_PO2", "pur_order", 2L, 1L);
        Long task1 = service.tasks(inst.getId()).get(0).getId();
        service.action(task1, 1L, "approved", "同意", null);

        inst = service.instance(inst.getId());
        assertEquals(2, inst.getCurrentStepNo());

        Long task2 = service.tasks(inst.getId()).stream().filter(t -> "pending".equals(t.getStatus())).findFirst().get().getId();
        service.action(task2, 1L, "approved", "同意", null);

        inst = service.instance(inst.getId());
        assertEquals("approved", inst.getStatus());
    }

    @Test
    void rejectEndsInstance() {
        service.createProcess(new ProcessSaveReq(
                "TEST_PO3", "测试审批3", "pur_order",
                List.of(new ProcessSaveReq.StepDef(1, "审批1", "role", "ADMIN", null, "serial"))));

        var inst = service.start("TEST_PO3", "pur_order", 3L, 1L);
        Long task1 = service.tasks(inst.getId()).get(0).getId();
        service.action(task1, 1L, "rejected", "不同意", null);

        inst = service.instance(inst.getId());
        assertEquals("rejected", inst.getStatus());
    }

    @Test
    void transferTask() {
        service.createProcess(new ProcessSaveReq(
                "TEST_PO4", "测试审批4", "pur_order",
                List.of(new ProcessSaveReq.StepDef(1, "审批1", "role", "ADMIN", 1L, "serial"))));

        var inst = service.start("TEST_PO4", "pur_order", 4L, 1L);
        Long task1 = service.tasks(inst.getId()).get(0).getId();
        service.action(task1, 1L, "transfer", "转给 2", 2L);

        var t = service.tasks(inst.getId()).get(0);
        assertEquals(2L, t.getAssigneeId());
    }

    @Test
    void duplicateStartRejected() {
        service.createProcess(new ProcessSaveReq(
                "TEST_PO5", "测试审批5", "pur_order",
                List.of(new ProcessSaveReq.StepDef(1, "审批1", "role", "ADMIN", null, "serial"))));

        service.start("TEST_PO5", "pur_order", 5L, 1L);
        assertThrows(BizException.class, () -> service.start("TEST_PO5", "pur_order", 5L, 1L));
    }
}
