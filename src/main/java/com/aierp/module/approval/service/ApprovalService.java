package com.aierp.module.approval.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.approval.dto.ProcessSaveReq;
import com.aierp.module.approval.entity.*;
import com.aierp.module.approval.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final ApprovalProcessMapper processMapper;
    private final ApprovalStepMapper stepMapper;
    private final ApprovalInstanceMapper instanceMapper;
    private final ApprovalTaskMapper taskMapper;

    @Transactional
    public ApprovalProcessEntity createProcess(ProcessSaveReq req) {
        if (processMapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ApprovalProcessEntity>()
                .eq(ApprovalProcessEntity::getCode, req.code())) > 0) {
            throw new BizException("流程编码已存在");
        }
        ApprovalProcessEntity p = new ApprovalProcessEntity();
        p.setCode(req.code());
        p.setName(req.name());
        p.setModuleCode(req.moduleCode());
        p.setStatus("enabled");
        processMapper.insert(p);
        saveSteps(p.getId(), req.steps());
        return p;
    }

    @Transactional
    public void updateProcess(Long id, ProcessSaveReq req) {
        ApprovalProcessEntity p = processMapper.selectById(id);
        if (p == null) throw new BizException("流程不存在");
        p.setName(req.name());
        p.setModuleCode(req.moduleCode());
        processMapper.updateById(p);
        stepMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ApprovalStepEntity>()
                .eq(ApprovalStepEntity::getProcessId, id));
        saveSteps(id, req.steps());
    }

    private void saveSteps(Long processId, List<ProcessSaveReq.StepDef> steps) {
        if (steps == null) return;
        for (ProcessSaveReq.StepDef s : steps) {
            ApprovalStepEntity e = new ApprovalStepEntity();
            e.setProcessId(processId);
            e.setStepNo(s.stepNo());
            e.setName(s.name());
            e.setApproverType(s.approverType());
            e.setApproverRole(s.approverRole());
            e.setApproverId(s.approverId());
            e.setNodeType(s.nodeType() == null ? "serial" : s.nodeType());
            stepMapper.insert(e);
        }
    }

    public ApprovalProcessEntity getProcess(Long id) {
        return processMapper.selectById(id);
    }

    public List<ApprovalStepEntity> steps(Long processId) {
        return stepMapper.findByProcessId(processId);
    }

    @Transactional
    public ApprovalInstanceEntity start(String processCode, String bizType, Long bizId, Long applicantId) {
        ApprovalProcessEntity proc = processMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ApprovalProcessEntity>()
                        .eq(ApprovalProcessEntity::getCode, processCode));
        if (proc == null) throw new BizException("流程不存在");
        if ("disabled".equals(proc.getStatus())) throw new BizException("流程已停用");

        // 检查是否已有进行中的实例
        ApprovalInstanceEntity exist = instanceMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ApprovalInstanceEntity>()
                        .eq(ApprovalInstanceEntity::getBizType, bizType)
                        .eq(ApprovalInstanceEntity::getBizId, bizId)
                        .eq(ApprovalInstanceEntity::getStatus, "pending"));
        if (exist != null) throw new BizException("该单据已有进行中的审批");

        List<ApprovalStepEntity> steps = stepMapper.findByProcessId(proc.getId());
        if (steps.isEmpty()) throw new BizException("流程未配置步骤");

        ApprovalInstanceEntity inst = new ApprovalInstanceEntity();
        inst.setProcessId(proc.getId());
        inst.setBizType(bizType);
        inst.setBizId(bizId);
        inst.setStatus("pending");
        inst.setCurrentStepNo(1);
        inst.setApplicantId(applicantId);
        instanceMapper.insert(inst);

        createTask(inst.getId(), steps.get(0));
        return inst;
    }

    private void createTask(Long instanceId, ApprovalStepEntity step) {
        ApprovalTaskEntity t = new ApprovalTaskEntity();
        t.setInstanceId(instanceId);
        t.setStepId(step.getId());
        t.setAssigneeId(step.getApproverId() != null ? step.getApproverId() : 0L);
        t.setStatus("pending");
        taskMapper.insert(t);
    }

    @Transactional
    public void action(Long taskId, Long operatorId, String action, String comment, Long transferTo) {
        ApprovalTaskEntity task = taskMapper.selectById(taskId);
        if (task == null) throw new BizException("任务不存在");
        if (!"pending".equals(task.getStatus())) throw new BizException("任务已处理");

        ApprovalInstanceEntity inst = instanceMapper.selectById(task.getInstanceId());
        if (inst == null) throw new BizException("实例不存在");

        // 转办
        if ("transfer".equals(action)) {
            if (transferTo == null) throw new BizException("转办对象不能为空");
            task.setAssigneeId(transferTo);
            taskMapper.updateById(task);
            return;
        }

        // 同意 / 驳回
        task.setStatus("approved".equals(action) ? "approved" : "rejected");
        task.setComment(comment);
        task.setCompletedAt(LocalDateTime.now());
        taskMapper.updateById(task);

        if ("rejected".equals(action)) {
            inst.setStatus("rejected");
            inst.setComment(comment);
            inst.setCompletedAt(LocalDateTime.now());
            instanceMapper.updateById(inst);
            return;
        }

        // 同意：推进到下一步
        List<ApprovalStepEntity> steps = stepMapper.findByProcessId(inst.getProcessId());
        int nextNo = inst.getCurrentStepNo() + 1;
        if (nextNo > steps.size()) {
            // 全部通过
            inst.setStatus("approved");
            inst.setCompletedAt(LocalDateTime.now());
            instanceMapper.updateById(inst);
        } else {
            inst.setCurrentStepNo(nextNo);
            instanceMapper.updateById(inst);
            // 查找下一步
            for (ApprovalStepEntity s : steps) {
                if (s.getStepNo() == nextNo) {
                    createTask(inst.getId(), s);
                    break;
                }
            }
        }
    }

    public ApprovalInstanceEntity instance(Long id) {
        return instanceMapper.selectById(id);
    }

    public List<ApprovalTaskEntity> tasks(Long instanceId) {
        return taskMapper.findByInstanceId(instanceId);
    }

    /** 流程列表（审批中心） */
    public List<ApprovalProcessEntity> listProcesses() {
        return processMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ApprovalProcessEntity>()
                .orderByDesc(ApprovalProcessEntity::getId));
    }

    /** 我的待办：附带实例、流程名与步骤名，便于列表直接展示与审批 */
    public List<java.util.Map<String, Object>> myPendingTasks(Long userId) {
        List<ApprovalTaskEntity> ts = taskMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ApprovalTaskEntity>()
                        .eq(ApprovalTaskEntity::getAssigneeId, userId)
                        .eq(ApprovalTaskEntity::getStatus, "pending")
                        .orderByDesc(ApprovalTaskEntity::getId));
        List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
        for (ApprovalTaskEntity t : ts) {
            ApprovalInstanceEntity inst = instanceMapper.selectById(t.getInstanceId());
            ApprovalProcessEntity proc = inst == null ? null : processMapper.selectById(inst.getProcessId());
            ApprovalStepEntity step = t.getStepId() == null ? null : stepMapper.selectById(t.getStepId());
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("taskId", t.getId());
            m.put("instanceId", t.getInstanceId());
            m.put("stepName", step == null ? null : step.getName());
            m.put("processName", proc == null ? null : proc.getName());
            m.put("bizType", inst == null ? null : inst.getBizType());
            m.put("bizId", inst == null ? null : inst.getBizId());
            m.put("applicantId", inst == null ? null : inst.getApplicantId());
            m.put("createdAt", t.getCreatedAt());
            out.add(m);
        }
        return out;
    }

    /** 实例列表（最近 N 条） */
    public List<ApprovalInstanceEntity> listInstances(int limit) {
        int n = Math.min(Math.max(limit, 1), 200);
        return instanceMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ApprovalInstanceEntity>()
                .orderByDesc(ApprovalInstanceEntity::getId)
                .last("LIMIT " + n));
    }
}
