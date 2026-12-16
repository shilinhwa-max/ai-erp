package com.aierp.module.crm;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.crm.dto.ContractSaveReq;
import com.aierp.module.crm.dto.OpportunitySaveReq;
import com.aierp.module.crm.entity.CrmContractEntity;
import com.aierp.module.crm.entity.CrmOpportunityEntity;
import com.aierp.module.crm.mapper.CrmContractMapper;
import com.aierp.module.crm.mapper.CrmOpportunityMapper;
import com.aierp.module.crm.service.CrmContractService;
import com.aierp.module.crm.service.CrmOpportunityService;
import com.aierp.module.system.service.CustomFieldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CRM：商机阶段单向前进、终态保护；合同状态机与日期校验 */
class CrmServiceTest {

    private CrmOpportunityMapper oppMapper;
    private CrmContractMapper contractMapper;
    private CrmOpportunityService oppService;
    private CrmContractService contractService;

    @BeforeEach
    void setUp() {
        oppMapper = Mockito.mock(CrmOpportunityMapper.class);
        contractMapper = Mockito.mock(CrmContractMapper.class);
        DocNoGenerator docNoGenerator = Mockito.mock(DocNoGenerator.class);
        EventPublisher eventPublisher = Mockito.mock(EventPublisher.class);
        CustomFieldService customFieldService = Mockito.mock(CustomFieldService.class);
        when(docNoGenerator.next("OPP")).thenReturn("OPP-20261019-0001");
        when(docNoGenerator.next("CT")).thenReturn("CT-20261019-0001");
        when(customFieldService.validateAndNormalizeExt(any(), any())).thenReturn(Map.of());
        when(customFieldService.serializeExt(any())).thenReturn("{}");
        oppService = new CrmOpportunityService(oppMapper, contractMapper,
                docNoGenerator, eventPublisher, customFieldService);
        contractService = new CrmContractService(contractMapper, oppMapper,
                docNoGenerator, eventPublisher, customFieldService);
    }

    private CrmOpportunityEntity opp(String stage) {
        CrmOpportunityEntity o = new CrmOpportunityEntity();
        o.setId(1L);
        o.setOppNo("OPP-1");
        o.setCustomerId(9L);
        o.setStage(stage);
        o.setWinRate(10);
        o.setEstAmount(new BigDecimal("1000"));
        return o;
    }

    @Test
    @DisplayName("阶段只能相邻前进：new → won 被拒绝")
    void stageMustAdvanceStepByStep() {
        when(oppMapper.selectById(1L)).thenReturn(opp("new"));
        BizException e = assertThrows(BizException.class, () -> oppService.changeStage(1L, "won"));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("不允许"));
    }

    @Test
    @DisplayName("相邻推进成功并同步赢单概率")
    void stageAdvance() {
        CrmOpportunityEntity o = opp("new");
        when(oppMapper.selectById(1L)).thenReturn(o);
        oppService.changeStage(1L, "qualify");
        assertEquals("qualify", o.getStage());
        assertEquals(30, o.getWinRate());
        verify(oppMapper).updateById(o);
    }

    @Test
    @DisplayName("赢单为终态，不能回退")
    void wonIsTerminal() {
        when(oppMapper.selectById(1L)).thenReturn(opp("won"));
        BizException e = assertThrows(BizException.class, () -> oppService.changeStage(1L, "negotiation"));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("输单可重新激活为 new")
    void lostCanReopen() {
        CrmOpportunityEntity o = opp("lost");
        when(oppMapper.selectById(1L)).thenReturn(o);
        oppService.changeStage(1L, "new");
        assertEquals("new", o.getStage());
    }

    @Test
    @DisplayName("已关联合同的商机不能删除")
    void deleteBlockedByContract() {
        when(oppMapper.selectById(1L)).thenReturn(opp("proposal"));
        when(contractMapper.selectCount(any())).thenReturn(2L);
        BizException e = assertThrows(BizException.class, () -> oppService.delete(1L));
        assertEquals(400, e.getCode());
        verify(oppMapper, never()).deleteById(1L);
    }

    @Test
    @DisplayName("合同结束日期早于开始日期 → 400")
    void contractDateValidation() {
        ContractSaveReq req = new ContractSaveReq();
        req.setCustomerId(9L);
        req.setName("年度框架合同");
        req.setStartDate(LocalDate.of(2026, 12, 1));
        req.setEndDate(LocalDate.of(2026, 1, 1));
        BizException e = assertThrows(BizException.class, () -> contractService.create(req));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("合同客户与商机客户不一致 → 400")
    void contractCustomerMismatch() {
        ContractSaveReq req = new ContractSaveReq();
        req.setCustomerId(8L);
        req.setOppId(1L);
        req.setName("合同");
        when(oppMapper.selectById(1L)).thenReturn(opp("negotiation"));
        BizException e = assertThrows(BizException.class, () -> contractService.create(req));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("合同状态机：草稿生效、生效后完成、重复生效 400")
    void contractStatusFlow() {
        CrmContractEntity c = new CrmContractEntity();
        c.setId(3L);
        c.setContractNo("CT-1");
        c.setStatus("draft");
        when(contractMapper.selectById(3L)).thenReturn(c);

        contractService.activate(3L);
        assertEquals("active", c.getStatus());

        contractService.close(3L, false);
        assertEquals("completed", c.getStatus());

        BizException e = assertThrows(BizException.class, () -> contractService.close(3L, true));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("漏斗按阶段聚合，未关闭商机数正确")
    void funnelAggregates() {
        when(oppMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("stage", "new", "cnt", 2L, "amount", new BigDecimal("3000")),
                Map.of("stage", "won", "cnt", 1L, "amount", new BigDecimal("5000"))));
        Map<String, Object> funnel = oppService.funnel();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> stages = (List<Map<String, Object>>) funnel.get("stages");
        assertEquals(6, stages.size());
        assertEquals(2L, funnel.get("openCount"));
        assertEquals(0, new BigDecimal("3000").compareTo((BigDecimal) stages.get(0).get("amount")));
    }
}
