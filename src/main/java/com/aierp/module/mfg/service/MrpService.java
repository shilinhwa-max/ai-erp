package com.aierp.module.mfg.service;

import com.aierp.module.mfg.entity.MfgBomEntity;
import com.aierp.module.mfg.entity.MfgBomItemEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 简易 MRP（需求规划）：按「毛需求 - 现有库存 - 在途采购 - 在产供给」计算净需求。
 *
 * 口径（与 docs/06 交付风险口径保持一致的「在途只缓解不计入可用」原则不同：
 * MRP 是计划口径，在途采购与在产产出作为预计供给参与净算，并在结果中单列，便于复核）：
 * - 毛需求 = 已提交/已审批销售订单未发数量 + 已下达生产订单未领用用料；
 * - 预计供给 = 现有库存 + 已审批采购订单未入库数量 + 已下达生产订单未完工数量；
 * - 净需求 = max(0, 毛需求 - 预计供给)；
 * - 若物料有启用 BOM，则按一层展开把净需求转为子件毛需求（子件若也有 BOM 则建议生产，否则建议采购）。
 */
@Service
public class MrpService {

    private final JdbcTemplate jdbc;
    private final BomService bomService;

    public MrpService(JdbcTemplate jdbc, BomService bomService) {
        this.jdbc = jdbc;
        this.bomService = bomService;
    }

    public Map<String, Object> plan(boolean expandBom) {
        Map<Long, BigDecimal> gross = new HashMap<>();
        Map<Long, BigDecimal> salesDemand = new HashMap<>();
        Map<Long, BigDecimal> moComponentDemand = new HashMap<>();
        Map<Long, BigDecimal> onHand = new HashMap<>();
        Map<Long, BigDecimal> inTransit = new HashMap<>();
        Map<Long, BigDecimal> moSupply = new HashMap<>();

        jdbc.query("SELECT i.material_id, SUM(i.qty - i.qty_delivered) AS qty " +
                        "FROM sal_order_item i JOIN sal_order o ON o.id = i.order_id " +
                        "WHERE o.is_deleted = 0 AND i.is_deleted = 0 " +
                        "AND o.status IN ('submitted','approved') AND i.qty > i.qty_delivered " +
                        "GROUP BY i.material_id",
                rs -> {
                    salesDemand.put(rs.getLong("material_id"), rs.getBigDecimal("qty"));
                });
        salesDemand.forEach((k, v) -> gross.merge(k, v, BigDecimal::add));

        jdbc.query("SELECT m.material_id, SUM(m.required_qty - m.issued_qty + m.returned_qty) AS qty " +
                        "FROM mfg_order_material m JOIN mfg_order o ON o.id = m.order_id " +
                        "WHERE o.is_deleted = 0 AND m.is_deleted = 0 " +
                        "AND o.status IN ('released','in_progress') " +
                        "AND (m.required_qty - m.issued_qty + m.returned_qty) > 0 " +
                        "GROUP BY m.material_id",
                rs -> {
                    moComponentDemand.put(rs.getLong("material_id"), rs.getBigDecimal("qty"));
                });
        moComponentDemand.forEach((k, v) -> gross.merge(k, v, BigDecimal::add));

        // 注：inv_stock 无 is_deleted 列（库存为物理行，随出入库更新/删除）
        jdbc.query("SELECT material_id, SUM(qty) AS qty FROM inv_stock GROUP BY material_id",
                rs -> {
                    onHand.put(rs.getLong("material_id"), rs.getBigDecimal("qty"));
                });

        jdbc.query("SELECT i.material_id, SUM(i.qty - i.qty_received) AS qty " +
                        "FROM pur_order_item i JOIN pur_order o ON o.id = i.order_id " +
                        "WHERE o.is_deleted = 0 AND i.is_deleted = 0 " +
                        "AND o.status = 'approved' AND i.qty > i.qty_received " +
                        "GROUP BY i.material_id",
                rs -> {
                    inTransit.put(rs.getLong("material_id"), rs.getBigDecimal("qty"));
                });

        jdbc.query("SELECT material_id, SUM(plan_qty - completed_qty) AS qty FROM mfg_order " +
                        "WHERE is_deleted = 0 AND status IN ('released','in_progress') " +
                        "AND plan_qty > completed_qty GROUP BY material_id",
                rs -> {
                    moSupply.put(rs.getLong("material_id"), rs.getBigDecimal("qty"));
                });

        // 一层 BOM 展开：把「生产件」的净需求转成子件毛需求
        if (expandBom) {
            List<Long> produced = new ArrayList<>();
            for (Map.Entry<Long, BigDecimal> e : new HashMap<>(gross).entrySet()) {
                Long materialId = e.getKey();
                BigDecimal net = netOf(materialId, e.getValue(), onHand, inTransit, moSupply);
                if (net.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                MfgBomEntity bom = bomService.enabledBom(materialId);
                if (bom == null) {
                    continue;
                }
                produced.add(materialId);
                BigDecimal baseQty = bom.getBaseQty() == null || bom.getBaseQty().compareTo(BigDecimal.ZERO) == 0
                        ? BigDecimal.ONE : bom.getBaseQty();
                for (MfgBomItemEntity item : bomService.directComponents(bom.getId())) {
                    BigDecimal childQty = net.divide(baseQty, 8, RoundingMode.HALF_UP)
                            .multiply(item.getQtyPer())
                            .multiply(BigDecimal.ONE.add(BomService.lossFactor(item.getLossRate())))
                            .setScale(4, RoundingMode.HALF_UP);
                    gross.merge(item.getComponentId(), childQty, BigDecimal::add);
                }
            }
        }

        List<MrpRow> rows = new ArrayList<>();
        Set<Long> materialIds = new HashSet<>(gross.keySet());
        materialIds.addAll(onHand.keySet());
        for (Long materialId : materialIds) {
            BigDecimal g = gross.getOrDefault(materialId, BigDecimal.ZERO);
            BigDecimal net = netOf(materialId, g, onHand, inTransit, moSupply);
            if (g.compareTo(BigDecimal.ZERO) <= 0 && net.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            MfgBomEntity bom = bomService.enabledBom(materialId);
            String suggestion = net.compareTo(BigDecimal.ZERO) <= 0
                    ? "供给充足"
                    : (bom != null ? "下达生产订单" : "采购补货");
            rows.add(new MrpRow(materialId, g.setScale(4, RoundingMode.HALF_UP),
                    onHand.getOrDefault(materialId, BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP),
                    inTransit.getOrDefault(materialId, BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP),
                    moSupply.getOrDefault(materialId, BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP),
                    net.setScale(4, RoundingMode.HALF_UP), bom != null, suggestion,
                    bom != null ? bom.getId() : null));
        }
        rows.sort(Comparator.comparing(MrpRow::netRequirement).reversed());

        Map<Long, Map<String, Object>> materialInfo = loadMaterialInfo(rows);
        List<Map<String, Object>> view = new ArrayList<>();
        for (MrpRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("materialId", row.materialId());
            Map<String, Object> info = materialInfo.get(row.materialId());
            item.put("code", info == null ? null : info.get("code"));
            item.put("name", info == null ? null : info.get("name"));
            item.put("unit", info == null ? null : info.get("unit"));
            item.put("grossDemand", row.grossDemand());
            item.put("onHand", row.onHand());
            item.put("inTransit", row.inTransit());
            item.put("openMoSupply", row.moSupply());
            item.put("netRequirement", row.netRequirement());
            item.put("hasBom", row.hasBom());
            item.put("bomId", row.bomId());
            item.put("suggestion", row.suggestion());
            view.add(item);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("asOf", LocalDateTime.now().toString());
        result.put("expandBom", expandBom);
        result.put("shortageCount", view.stream()
                .filter(v -> ((BigDecimal) v.get("netRequirement")).compareTo(BigDecimal.ZERO) > 0).count());
        result.put("rules", "毛需求=销售未发+生产未领；供给=库存+采购在途+在产未完工；净需求=max(0,毛需求-供给)");
        result.put("items", view);
        return result;
    }

    private BigDecimal netOf(Long materialId, BigDecimal gross, Map<Long, BigDecimal> onHand,
                             Map<Long, BigDecimal> inTransit, Map<Long, BigDecimal> moSupply) {
        BigDecimal supply = onHand.getOrDefault(materialId, BigDecimal.ZERO)
                .add(inTransit.getOrDefault(materialId, BigDecimal.ZERO))
                .add(moSupply.getOrDefault(materialId, BigDecimal.ZERO));
        BigDecimal net = gross.subtract(supply);
        return net.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : net;
    }

    private Map<Long, Map<String, Object>> loadMaterialInfo(List<MrpRow> rows) {
        Map<Long, Map<String, Object>> map = new HashMap<>();
        if (rows.isEmpty()) {
            return map;
        }
        List<Object> ids = new ArrayList<>();
        for (MrpRow row : rows) {
            ids.add(row.materialId());
        }
        String in = String.join(",", ids.stream().map(x -> "?").toList());
        jdbc.query("SELECT m.id, m.code, m.name, u.name AS unit_name FROM base_material m " +
                        "LEFT JOIN base_unit u ON u.id = m.unit_id WHERE m.id IN (" + in + ")",
                rs -> {
                    Map<String, Object> info = new HashMap<>();
                    info.put("code", rs.getString("code"));
                    info.put("name", rs.getString("name"));
                    info.put("unit", rs.getString("unit_name"));
                    map.put(rs.getLong("id"), info);
                }, ids.toArray());
        return map;
    }

    /** MRP 结果行 */
    public record MrpRow(Long materialId, BigDecimal grossDemand, BigDecimal onHand,
                         BigDecimal inTransit, BigDecimal moSupply, BigDecimal netRequirement,
                         boolean hasBom, String suggestion, Long bomId) {
    }
}
