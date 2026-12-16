package com.aierp.module.mfg.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.mfg.dto.BomSaveReq;
import com.aierp.module.mfg.entity.MfgBomEntity;
import com.aierp.module.mfg.entity.MfgBomItemEntity;
import com.aierp.module.mfg.mapper.MfgBomItemMapper;
import com.aierp.module.mfg.mapper.MfgBomMapper;
import com.aierp.module.system.service.CustomFieldService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 物料清单 BOM：多层结构、启停用、展开。
 * 同一成品允许多个版本，但同一时刻只有一个 enabled（启用新版本自动停用旧版本）。
 */
@Service
public class BomService {

    private static final String TABLE_KEY = "mfg_bom";
    private static final int MAX_DEPTH = 8;

    private final MfgBomMapper bomMapper;
    private final MfgBomItemMapper itemMapper;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final CustomFieldService customFieldService;

    public BomService(MfgBomMapper bomMapper, MfgBomItemMapper itemMapper,
                      DocNoGenerator docNoGenerator, EventPublisher eventPublisher,
                      CustomFieldService customFieldService) {
        this.bomMapper = bomMapper;
        this.itemMapper = itemMapper;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.customFieldService = customFieldService;
    }

    public Page<MfgBomEntity> page(long page, long size, Long materialId, String status) {
        Page<MfgBomEntity> result = bomMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<MfgBomEntity>()
                        .eq(materialId != null, MfgBomEntity::getMaterialId, materialId)
                        .eq(status != null && !status.isBlank(), MfgBomEntity::getStatus, status)
                        .orderByDesc(MfgBomEntity::getId));
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public MfgBomEntity require(Long id) {
        MfgBomEntity bom = bomMapper.selectById(id);
        if (bom == null) {
            throw new BizException(404, "BOM 不存在");
        }
        fillExt(bom);
        return bom;
    }

    private void fillExt(MfgBomEntity bom) {
        bom.setExt(customFieldService.parseExt(bom.getExtJson()));
    }

    public List<MfgBomItemEntity> items(Long bomId) {
        return itemMapper.selectList(new LambdaQueryWrapper<MfgBomItemEntity>()
                .eq(MfgBomItemEntity::getBomId, bomId)
                .orderByAsc(MfgBomItemEntity::getLineNo));
    }

    /** 已启用的 BOM（无则返回 null） */
    public MfgBomEntity enabledBom(Long materialId) {
        return bomMapper.selectOne(new LambdaQueryWrapper<MfgBomEntity>()
                .eq(MfgBomEntity::getMaterialId, materialId)
                .eq(MfgBomEntity::getStatus, "enabled")
                .orderByDesc(MfgBomEntity::getId)
                .last("LIMIT 1"));
    }

    @Transactional
    public Long create(BomSaveReq req) {
        validateItems(req.getMaterialId(), req.getItems());
        MfgBomEntity bom = new MfgBomEntity();
        bom.setBomNo(docNoGenerator.next("BM"));
        bom.setMaterialId(req.getMaterialId());
        bom.setVersion(req.getVersion() == null || req.getVersion().isBlank() ? "V1.0" : req.getVersion().trim());
        bom.setBaseQty(req.getBaseQty() == null ? BigDecimal.ONE : req.getBaseQty());
        bom.setStatus("draft");
        bom.setRemark(req.getRemark());
        bom.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        bomMapper.insert(bom);
        writeItems(bom.getId(), req.getItems());
        eventPublisher.publish("mfg", "bom", bom.getId(), "created",
                "BOM " + bom.getBomNo() + " 已创建",
                Map.of("bomNo", bom.getBomNo(), "itemCount", req.getItems().size()));
        return bom.getId();
    }

    @Transactional
    public void update(Long id, BomSaveReq req) {
        MfgBomEntity bom = require(id);
        if (!"draft".equals(bom.getStatus())) {
            throw new BizException(400, "仅草稿 BOM 可修改，已启用版本请新建版本");
        }
        validateItems(req.getMaterialId(), req.getItems());
        bom.setMaterialId(req.getMaterialId());
        bom.setVersion(req.getVersion() == null || req.getVersion().isBlank() ? bom.getVersion() : req.getVersion().trim());
        bom.setBaseQty(req.getBaseQty() == null ? BigDecimal.ONE : req.getBaseQty());
        bom.setRemark(req.getRemark());
        bom.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt(TABLE_KEY, req.getExt())));
        bomMapper.updateById(bom);
        itemMapper.delete(new LambdaQueryWrapper<MfgBomItemEntity>().eq(MfgBomItemEntity::getBomId, id));
        writeItems(id, req.getItems());
    }

    /** 启用：同成品其它已启用版本自动停用（单一生效版本） */
    @Transactional
    public void enable(Long id) {
        MfgBomEntity bom = require(id);
        if ("enabled".equals(bom.getStatus())) {
            return;
        }
        if (items(id).isEmpty()) {
            throw new BizException(400, "BOM 无子件，不能启用");
        }
        List<MfgBomEntity> others = bomMapper.selectList(new LambdaQueryWrapper<MfgBomEntity>()
                .eq(MfgBomEntity::getMaterialId, bom.getMaterialId())
                .eq(MfgBomEntity::getStatus, "enabled"));
        for (MfgBomEntity other : others) {
            other.setStatus("disabled");
            bomMapper.updateById(other);
        }
        bom.setStatus("enabled");
        bomMapper.updateById(bom);
        eventPublisher.publish("mfg", "bom", id, "enabled", "BOM " + bom.getBomNo() + " 已启用",
                Map.of("bomNo", bom.getBomNo(), "materialId", bom.getMaterialId()));
    }

    @Transactional
    public void disable(Long id) {
        MfgBomEntity bom = require(id);
        if (!"enabled".equals(bom.getStatus())) {
            throw new BizException(400, "仅已启用 BOM 可停用");
        }
        bom.setStatus("disabled");
        bomMapper.updateById(bom);
        eventPublisher.publish("mfg", "bom", id, "disabled", "BOM " + bom.getBomNo() + " 已停用",
                Map.of("bomNo", bom.getBomNo()));
    }

    @Transactional
    public void delete(Long id) {
        MfgBomEntity bom = require(id);
        if ("enabled".equals(bom.getStatus())) {
            throw new BizException(400, "已启用 BOM 不能删除，请先停用");
        }
        bomMapper.deleteById(id);
        itemMapper.delete(new LambdaQueryWrapper<MfgBomItemEntity>().eq(MfgBomItemEntity::getBomId, id));
    }

    /** 第一层子件（生产订单用料来源） */
    public List<MfgBomItemEntity> directComponents(Long bomId) {
        return items(bomId);
    }

    /**
     * 多层展开为末级物料需求（含中间层用量换算）。
     * 若某物料无启用 BOM，则作为末级返回。
     */
    public List<ExplodeRow> explode(Long materialId, BigDecimal qty) {
        List<ExplodeRow> out = new ArrayList<>();
        explodeRec(materialId, qty, 1, new HashSet<>(), out);
        return out;
    }

    private void explodeRec(Long materialId, BigDecimal qty, int level, Set<Long> path, List<ExplodeRow> out) {
        if (level > MAX_DEPTH) {
            throw new BizException(400, "BOM 层级超过 " + MAX_DEPTH + " 层，疑似循环引用");
        }
        if (!path.add(materialId)) {
            throw new BizException(400, "BOM 存在循环引用：物料 " + materialId);
        }
        MfgBomEntity bom = enabledBom(materialId);
        if (bom == null) {
            out.add(new ExplodeRow(materialId, qty.setScale(4, RoundingMode.HALF_UP), level));
            path.remove(materialId);
            return;
        }
        for (MfgBomItemEntity item : items(bom.getId())) {
            BigDecimal childQty = qty
                    .divide(bom.getBaseQty() == null || bom.getBaseQty().compareTo(BigDecimal.ZERO) == 0
                            ? BigDecimal.ONE : bom.getBaseQty(), 8, RoundingMode.HALF_UP)
                    .multiply(item.getQtyPer())
                    .multiply(BigDecimal.ONE.add(lossFactor(item.getLossRate())))
                    .setScale(4, RoundingMode.HALF_UP);
            explodeRec(item.getComponentId(), childQty, level + 1, path, out);
        }
        path.remove(materialId);
    }

    private void validateItems(Long materialId, List<BomSaveReq.Item> items) {
        if (items == null || items.isEmpty()) {
            throw new BizException(400, "BOM 子件不能为空");
        }
        Set<Long> seen = new HashSet<>();
        for (BomSaveReq.Item item : items) {
            if (item.getComponentId().equals(materialId)) {
                throw new BizException(400, "子件不能与成品相同（自身引用）");
            }
            if (!seen.add(item.getComponentId())) {
                throw new BizException(400, "同一子件不能重复出现，请合并数量");
            }
        }
    }

    private void writeItems(Long bomId, List<BomSaveReq.Item> items) {
        int lineNo = 1;
        for (BomSaveReq.Item item : items) {
            MfgBomItemEntity row = new MfgBomItemEntity();
            row.setBomId(bomId);
            row.setLineNo(lineNo++);
            row.setComponentId(item.getComponentId());
            row.setQtyPer(item.getQtyPer());
            row.setLossRate(item.getLossRate() == null ? BigDecimal.ZERO : item.getLossRate());
            row.setRemark(item.getRemark());
            itemMapper.insert(row);
        }
    }

    public static BigDecimal lossFactor(BigDecimal lossRate) {
        if (lossRate == null || lossRate.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return lossRate.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
    }

    /** 展开结果行 */
    public record ExplodeRow(Long materialId, BigDecimal qty, int level) {
    }
}
