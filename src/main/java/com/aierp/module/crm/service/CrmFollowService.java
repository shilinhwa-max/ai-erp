package com.aierp.module.crm.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.crm.dto.FollowSaveReq;
import com.aierp.module.crm.entity.CrmFollowEntity;
import com.aierp.module.crm.entity.CrmOpportunityEntity;
import com.aierp.module.crm.mapper.CrmFollowMapper;
import com.aierp.module.crm.mapper.CrmOpportunityMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** CRM 跟进记录：客户/商机维度的拜访、电话、邮件等触点台账 */
@Service
public class CrmFollowService {

    private final CrmFollowMapper followMapper;
    private final CrmOpportunityMapper oppMapper;

    public CrmFollowService(CrmFollowMapper followMapper, CrmOpportunityMapper oppMapper) {
        this.followMapper = followMapper;
        this.oppMapper = oppMapper;
    }

    public Page<CrmFollowEntity> page(long page, long size, Long customerId, Long oppId) {
        return followMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<CrmFollowEntity>()
                        .eq(customerId != null, CrmFollowEntity::getCustomerId, customerId)
                        .eq(oppId != null, CrmFollowEntity::getOppId, oppId)
                        .orderByDesc(CrmFollowEntity::getFollowTime)
                        .orderByDesc(CrmFollowEntity::getId));
    }

    @Transactional
    public Long create(FollowSaveReq req) {
        if (req.getOppId() != null) {
            CrmOpportunityEntity opp = oppMapper.selectById(req.getOppId());
            if (opp == null) {
                throw new BizException(404, "关联商机不存在");
            }
            if (!opp.getCustomerId().equals(req.getCustomerId())) {
                throw new BizException(400, "跟进客户与商机客户不一致");
            }
        }
        CrmFollowEntity row = new CrmFollowEntity();
        row.setCustomerId(req.getCustomerId());
        row.setOppId(req.getOppId());
        row.setFollowTime(req.getFollowTime() == null ? LocalDateTime.now() : req.getFollowTime());
        row.setFollowType(req.getFollowType() == null || req.getFollowType().isBlank()
                ? "call" : req.getFollowType());
        row.setContent(req.getContent().trim());
        row.setNextAction(req.getNextAction());
        row.setNextDate(req.getNextDate());
        followMapper.insert(row);
        return row.getId();
    }

    @Transactional
    public void delete(Long id) {
        if (followMapper.selectById(id) == null) {
            throw new BizException(404, "跟进记录不存在");
        }
        followMapper.deleteById(id);
    }
}
