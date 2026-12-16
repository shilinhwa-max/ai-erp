package com.aierp.module.crm.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.crm.dto.OpportunitySaveReq;
import com.aierp.module.crm.entity.CrmContractEntity;
import com.aierp.module.crm.entity.CrmOpportunityEntity;
import com.aierp.module.crm.mapper.CrmContractMapper;
import com.aierp.module.crm.mapper.CrmOpportunityMapper;
import com.aierp.module.system.service.CustomFieldService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * CRM 商机：阶段推进（new → qualify → proposal → negotiation → won/lost）、销售漏斗。
 * 阶段只能单向前进或置为输单；赢单/输单为终态，输单可重新激活为 new。
 */
@Service
public class CrmOpportunityService {

    private static final String TABLE_KEY = "crm_opportunity";

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "new", Set.of("qualify", "lost"),
            "qualify", Set.of("proposal", "lost"),
            "proposal", Set.of("negotiation", "lost"),
            "negotiation", Set.of("won", "lost"),
            "won", Set.of(),
            "lost", Set.of("new")
    );

    private static final Map<String, Integer> DEFAULT_WIN_RATE = Map.of(
            "new", 10, "qualify", 30, "proposal", 50, "negotiation", 70, "won", 100, "lost", 0
    );

    private final CrmOpportunityMapper oppMapper;
    private final CrmContractMapper contractMapper;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public CrmOpportunityService(CrmOpportunityMapper oppMapper, CrmContractMapper contractMapper,
                                 DocNoGenerator docNoGenerator, EventPublisher eventPublisher,
                                 CustomFieldService customFieldService) {
        this.oppMapper = oppMapper;
        this.contractMapper = contractMapper;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<CrmOpportunityEntity> page(long page, long size, String stage, Long customerId) {
        Page<CrmOpportunityEntity> result = oppMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<CrmOpportunityEntity>()
                        .eq(stage != null && !stage.isBlank(), CrmOpportunityEntity::getStage, stage)
                        .eq(customerId != null, CrmOpportunityEntity::getCustomerId, customerId)
                        .orderByDesc(CrmOpportunityEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public CrmOpportunityEntity require(Long id) {
        CrmOpportunityEntity opp = oppMapper.selectById(id);
        if (opp == null) {
            throw new BizException(404, "商机不存在");
        }
        fillExt(opp);
        return opp;
    }

    private void fillExt(CrmOpportunityEntity opp) {
        opp.setExt(customFieldService.parseExt(opp.getExtJson()));
    }

    @Transactional
    public Long create(OpportunitySaveReq req) {
        CrmOpportunityEntity opp = new CrmOpportunityEntity();
        opp.setOppNo(docNoGenerator.next("OPP"));
        opp.setCustomerId(req.getCustomerId());
        opp.setName(req.getName().trim());
        opp.setStage("new");
        opp.setEstAmount(req.getEstAmount() == null ? BigDecimal.ZERO : req.getEstAmount());
        opp.setWinRate(req.getWinRate() == null ? DEFAULT_WIN_RATE.get("new") : req.getWinRate());
        opp.setOwnerId(req.getOwnerId());
        opp.setExpectedCloseDate(req.getExpectedCloseDate());
        opp.setSource(req.getSource());
        opp.setRemark(req.getRemark());
        opp.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        oppMapper.insert(opp);
        eventPublisher.publish("crm", "opportunity", opp.getId(), "created",
                "商机 " + opp.getOppNo() + " 已创建",
                Map.of("oppNo", opp.getOppNo(), "customerId", req.getCustomerId()));
        return opp.getId();
    }

    @Transactional
    public void update(Long id, OpportunitySaveReq req) {
        CrmOpportunityEntity opp = require(id);
        if ("won".equals(opp.getStage())) {
            throw new BizException(400, "已赢单商机不可修改");
        }
        opp.setCustomerId(req.getCustomerId());
        opp.setName(req.getName().trim());
        opp.setEstAmount(req.getEstAmount() == null ? BigDecimal.ZERO : req.getEstAmount());
        opp.setOwnerId(req.getOwnerId());
        opp.setExpectedCloseDate(req.getExpectedCloseDate());
        opp.setSource(req.getSource());
        opp.setRemark(req.getRemark());
        if (req.getWinRate() != null) {
            opp.setWinRate(req.getWinRate());
        }
        opp.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        oppMapper.updateById(opp);
    }

    /** 阶段推进：仅允许相邻前进或输单 */
    @Transactional
    public void changeStage(Long id, String target) {
        CrmOpportunityEntity opp = require(id);
        if (target == null || target.isBlank()) {
            throw new BizException(400, "目标阶段不能为空");
        }
        if (target.equals(opp.getStage())) {
            return;
        }
        Set<String> allowed = TRANSITIONS.getOrDefault(opp.getStage(), Set.of());
        if (!allowed.contains(target)) {
            throw new BizException(400, "不允许的阶段流转：" + opp.getStage() + " → " + target);
        }
        String from = opp.getStage();
        opp.setStage(target);
        opp.setWinRate(DEFAULT_WIN_RATE.getOrDefault(target, opp.getWinRate()));
        oppMapper.updateById(opp);
        eventPublisher.publish("crm", "opportunity", id, "stage_" + target,
                "商机 " + opp.getOppNo() + " 阶段 " + from + " → " + target,
                Map.of("oppNo", opp.getOppNo(), "from", from, "to", target));
    }

    @Transactional
    public void delete(Long id) {
        CrmOpportunityEntity opp = require(id);
        Long contracts = contractMapper.selectCount(new LambdaQueryWrapper<CrmContractEntity>()
                .eq(CrmContractEntity::getOppId, id));
        if (contracts != null && contracts > 0) {
            throw new BizException(400, "该商机已关联合同，不能删除");
        }
        oppMapper.deleteById(id);
    }

    /** 销售漏斗：各阶段商机数与预计金额 */
    public Map<String, Object> funnel() {
        QueryWrapper<CrmOpportunityEntity> qw = new QueryWrapper<>();
        qw.select("stage", "COUNT(*) AS cnt", "COALESCE(SUM(est_amount),0) AS amount")
                .groupBy("stage");
        List<Map<String, Object>> rows = oppMapper.selectMaps(qw);
        Map<String, Map<String, Object>> byStage = new LinkedHashMap<>();
        for (String stage : List.of("new", "qualify", "proposal", "negotiation", "won", "lost")) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("stage", stage);
            item.put("count", 0);
            item.put("amount", BigDecimal.ZERO);
            byStage.put(stage, item);
        }
        for (Map<String, Object> row : rows) {
            String stage = String.valueOf(row.get("stage"));
            Map<String, Object> item = byStage.computeIfAbsent(stage, s -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("stage", s);
                m.put("count", 0);
                m.put("amount", BigDecimal.ZERO);
                return m;
            });
            item.put("count", ((Number) row.getOrDefault("cnt", 0)).longValue());
            item.put("amount", row.get("amount"));
        }
        List<Map<String, Object>> stages = new ArrayList<>(byStage.values());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stages", stages);
        result.put("openCount", stages.stream()
                .filter(s -> !"won".equals(s.get("stage")) && !"lost".equals(s.get("stage")))
                .mapToLong(s -> ((Number) s.get("count")).longValue()).sum());
        return result;
    }
}
