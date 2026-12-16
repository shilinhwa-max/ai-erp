package com.aierp.module.crm.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.crm.dto.ContractSaveReq;
import com.aierp.module.crm.entity.CrmContractEntity;
import com.aierp.module.crm.entity.CrmOpportunityEntity;
import com.aierp.module.crm.mapper.CrmContractMapper;
import com.aierp.module.crm.mapper.CrmOpportunityMapper;
import com.aierp.module.system.service.CustomFieldService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * CRM 合同：draft → active（生效）→ completed / terminated。
 * 合同金额与税率仅作台账口径，不与销售订单自动勾稽。
 */
@Service
public class CrmContractService {

    private static final String TABLE_KEY = "crm_contract";

    private final CrmContractMapper contractMapper;
    private final CrmOpportunityMapper oppMapper;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public CrmContractService(CrmContractMapper contractMapper, CrmOpportunityMapper oppMapper,
                              DocNoGenerator docNoGenerator, EventPublisher eventPublisher,
                              CustomFieldService customFieldService) {
        this.contractMapper = contractMapper;
        this.oppMapper = oppMapper;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<CrmContractEntity> page(long page, long size, String status, Long customerId) {
        Page<CrmContractEntity> result = contractMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<CrmContractEntity>()
                        .eq(status != null && !status.isBlank(), CrmContractEntity::getStatus, status)
                        .eq(customerId != null, CrmContractEntity::getCustomerId, customerId)
                        .orderByDesc(CrmContractEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public CrmContractEntity require(Long id) {
        CrmContractEntity contract = contractMapper.selectById(id);
        if (contract == null) {
            throw new BizException(404, "合同不存在");
        }
        fillExt(contract);
        return contract;
    }

    private void fillExt(CrmContractEntity contract) {
        contract.setExt(customFieldService.parseExt(contract.getExtJson()));
    }

    @Transactional
    public Long create(ContractSaveReq req) {
        validateDates(req);
        if (req.getOppId() != null) {
            CrmOpportunityEntity opp = oppMapper.selectById(req.getOppId());
            if (opp == null) {
                throw new BizException(404, "关联商机不存在");
            }
            if (!opp.getCustomerId().equals(req.getCustomerId())) {
                throw new BizException(400, "合同客户与商机客户不一致");
            }
        }
        CrmContractEntity contract = new CrmContractEntity();
        contract.setContractNo(docNoGenerator.next("CT"));
        contract.setCustomerId(req.getCustomerId());
        contract.setOppId(req.getOppId());
        contract.setName(req.getName().trim());
        contract.setSignDate(req.getSignDate() == null ? LocalDate.now() : req.getSignDate());
        contract.setStartDate(req.getStartDate());
        contract.setEndDate(req.getEndDate());
        contract.setAmount(req.getAmount() == null ? BigDecimal.ZERO : req.getAmount());
        contract.setTaxRate(req.getTaxRate() == null ? BigDecimal.ZERO : req.getTaxRate());
        contract.setStatus("draft");
        contract.setRemark(req.getRemark());
        contract.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        contractMapper.insert(contract);
        eventPublisher.publish("crm", "contract", contract.getId(), "created",
                "合同 " + contract.getContractNo() + " 已创建",
                Map.of("contractNo", contract.getContractNo(), "amount", contract.getAmount()));
        return contract.getId();
    }

    @Transactional
    public void update(Long id, ContractSaveReq req) {
        CrmContractEntity contract = require(id);
        if (!"draft".equals(contract.getStatus())) {
            throw new BizException(400, "仅草稿合同可修改");
        }
        validateDates(req);
        contract.setCustomerId(req.getCustomerId());
        contract.setOppId(req.getOppId());
        contract.setName(req.getName().trim());
        contract.setSignDate(req.getSignDate() == null ? contract.getSignDate() : req.getSignDate());
        contract.setStartDate(req.getStartDate());
        contract.setEndDate(req.getEndDate());
        contract.setAmount(req.getAmount() == null ? BigDecimal.ZERO : req.getAmount());
        contract.setTaxRate(req.getTaxRate() == null ? BigDecimal.ZERO : req.getTaxRate());
        contract.setRemark(req.getRemark());
        contract.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        contractMapper.updateById(contract);
    }

    /** 生效：draft → active */
    @Transactional
    public void activate(Long id) {
        CrmContractEntity contract = require(id);
        if (!"draft".equals(contract.getStatus())) {
            throw new BizException(400, "仅草稿合同可生效");
        }
        contract.setStatus("active");
        contractMapper.updateById(contract);
        eventPublisher.publish("crm", "contract", id, "active",
                "合同 " + contract.getContractNo() + " 已生效", Map.of("contractNo", contract.getContractNo()));
    }

    /** 完成 / 终止：仅 active 可流转 */
    @Transactional
    public void close(Long id, boolean terminate) {
        CrmContractEntity contract = require(id);
        if (!"active".equals(contract.getStatus())) {
            throw new BizException(400, "仅生效中的合同可完成/终止");
        }
        String target = terminate ? "terminated" : "completed";
        contract.setStatus(target);
        contractMapper.updateById(contract);
        eventPublisher.publish("crm", "contract", id, target,
                "合同 " + contract.getContractNo() + " 已" + (terminate ? "终止" : "完成"),
                Map.of("contractNo", contract.getContractNo()));
    }

    @Transactional
    public void delete(Long id) {
        CrmContractEntity contract = require(id);
        if (!"draft".equals(contract.getStatus())) {
            throw new BizException(400, "仅草稿合同可删除");
        }
        contractMapper.deleteById(id);
    }

    private void validateDates(ContractSaveReq req) {
        if (req.getStartDate() != null && req.getEndDate() != null
                && req.getEndDate().isBefore(req.getStartDate())) {
            throw new BizException(400, "合同结束日期不能早于开始日期");
        }
    }
}
