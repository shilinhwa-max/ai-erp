package com.aierp.module.ai.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.ai.dsl.DslExecutor;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.mapper.InvStockMapper;
import com.aierp.module.purchase.entity.PurOrderEntity;
import com.aierp.module.purchase.entity.PurOrderItemEntity;
import com.aierp.module.purchase.mapper.PurOrderItemMapper;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import com.aierp.module.sale.entity.SalOrderEntity;
import com.aierp.module.sale.entity.SalOrderItemEntity;
import com.aierp.module.sale.mapper.SalOrderItemMapper;
import com.aierp.module.sale.mapper.SalOrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 交付风险确定性分析（C05 批量查询 / C06 在途口径 / E02 确定性查询口径）。
 *
 * C05：订单明细、库存、在途采购全部批量查询（≤5 次查询，与订单/明细数量无关），
 * 替代原先「每明细查库存、每明细×每采购单查明细」的 N×M 查询。
 *
 * C06 口径（每次回答的 evidence.calc 都会引用）：
 * - 未清量 = qty - qty_delivered（仅 approved 销售订单）
 * - 缺料 = 库存现存量合计 &lt; 未清量（保守口径：在途不计入可用量，仅作缓解提示）
 * - 在途量 = 状态 approved 的采购订单行 (qty - qty_received) 按物料求和；
 *   不含草稿/已关闭/已取消采购订单；入库以过账为准（已过账才计 received）
 * - 逾期 = expect_date &lt; 今天且未清完；临期 = 距承诺交货 ≤ 7 天
 * 全部为规则计算，非模型预测。
 */
@Service
public class DeliveryRiskService {

    public static final String CALC_RULES =
            "未清量=qty-qty_delivered（approved 销售订单）；"
                    + "缺料=现存量合计<未清量（保守口径：在途不计入可用量，仅作缓解提示）；"
                    + "逾期=expect_date<今天；"
                    + "在途=状态 approved 的采购订单行(qty-qty_received)按物料求和，不含草稿/已关闭/已取消，入库以过账为准。"
                    + "规则计算，非模型预测。";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int APPROVED_PURCHASE_LIMIT = 1000;

    private final SalOrderMapper orderMapper;
    private final SalOrderItemMapper orderItemMapper;
    private final InvStockMapper stockMapper;
    private final PurOrderMapper purOrderMapper;
    private final PurOrderItemMapper purOrderItemMapper;

    public DeliveryRiskService(SalOrderMapper orderMapper, SalOrderItemMapper orderItemMapper,
                               InvStockMapper stockMapper, PurOrderMapper purOrderMapper,
                               PurOrderItemMapper purOrderItemMapper) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.stockMapper = stockMapper;
        this.purOrderMapper = purOrderMapper;
        this.purOrderItemMapper = purOrderItemMapper;
    }

    /** 分析结果：data 节点 + 口径 calc 文本 */
    public record Report(ObjectNode data, String calc) {
    }

    public Report analyze(Long orderId, DslExecutor.DataScope scope) {
        LambdaQueryWrapper<SalOrderEntity> orderWrapper = new LambdaQueryWrapper<SalOrderEntity>()
                .eq(SalOrderEntity::getStatus, "approved")
                .eq(orderId != null, SalOrderEntity::getId, orderId)
                .orderByAsc(SalOrderEntity::getExpectDate)
                .last("LIMIT 200");
        applyScope(orderWrapper, SalOrderEntity::getCreateBy, scope);
        List<SalOrderEntity> orders = orderMapper.selectList(orderWrapper);
        if (orders.isEmpty()) {
            throw new BizException(404, orderId == null ? "没有已审核的销售订单" : "订单不存在或未审核: " + orderId);
        }

        // 批量 1：全部订单明细
        List<Long> orderIds = orders.stream().map(SalOrderEntity::getId).toList();
        List<SalOrderItemEntity> allItems = orderItemMapper.selectList(
                new LambdaQueryWrapper<SalOrderItemEntity>().in(SalOrderItemEntity::getOrderId, orderIds));
        Map<Long, List<SalOrderItemEntity>> itemsByOrder = new LinkedHashMap<>();
        for (SalOrderItemEntity it : allItems) {
            itemsByOrder.computeIfAbsent(it.getOrderId(), k -> new ArrayList<>()).add(it);
        }

        // 关注物料：所有未清明细的物料
        List<Long> watchMaterials = allItems.stream()
                .filter(it -> unsettled(it).compareTo(BigDecimal.ZERO) > 0)
                .map(SalOrderItemEntity::getMaterialId)
                .distinct()
                .toList();

        // 批量 2：库存
        Map<Long, BigDecimal> stockByMaterial = new HashMap<>();
        if (!watchMaterials.isEmpty()) {
            List<InvStockEntity> stocks = stockMapper.selectList(new LambdaQueryWrapper<InvStockEntity>()
                    .in(InvStockEntity::getMaterialId, watchMaterials));
            for (InvStockEntity s : stocks) {
                stockByMaterial.merge(s.getMaterialId(), s.getQty(), BigDecimal::add);
            }
        }

        // 批量 3+4：在途采购（approved 采购单 → 其明细）
        Map<Long, BigDecimal> inTransitByMaterial = new HashMap<>();
        if (!watchMaterials.isEmpty()) {
            List<PurOrderEntity> approvedPur = purOrderMapper.selectList(
                    new LambdaQueryWrapper<PurOrderEntity>()
                            .eq(PurOrderEntity::getStatus, "approved")
                            .last("LIMIT " + APPROVED_PURCHASE_LIMIT));
            if (!approvedPur.isEmpty()) {
                List<Long> purIds = approvedPur.stream().map(PurOrderEntity::getId).toList();
                List<PurOrderItemEntity> purItems = purOrderItemMapper.selectList(
                        new LambdaQueryWrapper<PurOrderItemEntity>()
                                .in(PurOrderItemEntity::getOrderId, purIds)
                                .in(PurOrderItemEntity::getMaterialId, watchMaterials));
                for (PurOrderItemEntity pi : purItems) {
                    BigDecimal open = pi.getQty().subtract(pi.getQtyReceived());
                    if (open.compareTo(BigDecimal.ZERO) > 0) {
                        inTransitByMaterial.merge(pi.getMaterialId(), open, BigDecimal::add);
                    }
                }
            }
        }

        LocalDate today = LocalDate.now();
        ArrayNode risks = MAPPER.createArrayNode();
        int itemCount = 0;
        for (SalOrderEntity order : orders) {
            List<SalOrderItemEntity> items = itemsByOrder.getOrDefault(order.getId(), List.of());
            ObjectNode orderNode = MAPPER.createObjectNode();
            orderNode.put("orderId", order.getId());
            orderNode.put("docNo", order.getDocNo());
            orderNode.put("expectDate", order.getExpectDate() == null ? "" : order.getExpectDate().toString());
            orderNode.put("totalAmount", order.getTotalAmount());
            ArrayNode itemArr = orderNode.putArray("items");
            List<String> reasons = new ArrayList<>();
            String level = "low";
            for (SalOrderItemEntity item : items) {
                BigDecimal unsettled = unsettled(item);
                if (unsettled.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                itemCount++;
                ObjectNode in = itemArr.addObject();
                in.put("materialId", item.getMaterialId());
                in.put("qty", item.getQty());
                in.put("qtyDelivered", item.getQtyDelivered());
                in.put("unsettledQty", unsettled);
                BigDecimal stockTotal = stockByMaterial.getOrDefault(item.getMaterialId(), BigDecimal.ZERO);
                in.put("stockTotal", stockTotal);
                boolean shortage = stockTotal.compareTo(unsettled) < 0;
                in.put("stockShortage", shortage);
                if (shortage) {
                    reasons.add("物料 " + item.getMaterialId() + " 缺料：现存量 " + stockTotal + " < 未清 " + unsettled);
                    level = "high";
                }
                BigDecimal inTransit = inTransitByMaterial.getOrDefault(item.getMaterialId(), BigDecimal.ZERO);
                in.put("purchaseInTransit", inTransit);
            }
            if (itemArr.isEmpty()) {
                continue;
            }
            if (order.getExpectDate() != null) {
                long daysLeft = ChronoUnit.DAYS.between(today, order.getExpectDate());
                orderNode.put("daysToDue", daysLeft);
                if (daysLeft < 0) {
                    reasons.add("已逾期 " + (-daysLeft) + " 天（承诺交货 " + order.getExpectDate() + "）");
                    level = "high";
                } else if (daysLeft <= 7 && "low".equals(level)) {
                    reasons.add("临期：距承诺交货 " + daysLeft + " 天");
                    level = "medium";
                }
            } else {
                orderNode.put("daysToDue", -1);
            }
            orderNode.put("riskLevel", level);
            orderNode.put("reasons", String.join("; ", reasons));
            orderNode.put("inTransitCover", "见 items.purchaseInTransit（口径见 calc）");
            risks.add(orderNode);
        }

        ObjectNode data = MAPPER.createObjectNode();
        data.put("analyzedOrders", orders.size());
        data.put("riskOrders", risks.size());
        data.put("calc", CALC_RULES);
        data.set("risks", risks);
        ObjectNode meta = data.putObject("queryMeta");
        meta.put("inTransitDefinition", "approved 采购订单行(qty-qty_received)按物料求和，不含草稿/已关闭/已取消；入库以过账为准");
        meta.put("inTransitNotCountedAsAvailable", true);
        meta.put("asOf", LocalDateTime.now().toString());
        meta.put("batchedQueries", true);
        return new Report(data, CALC_RULES);
    }

    private static BigDecimal unsettled(SalOrderItemEntity item) {
        BigDecimal delivered = item.getQtyDelivered() == null ? BigDecimal.ZERO : item.getQtyDelivered();
        return item.getQty().subtract(delivered);
    }

    private static <T> void applyScope(LambdaQueryWrapper<T> wrapper, SFunction<T, ?> createByColumn,
                                       DslExecutor.DataScope scope) {
        if (scope == null) {
            return;
        }
        if (scope.scope() == 3) {
            wrapper.eq(createByColumn, scope.userId());
        } else if (scope.scope() == 2 && scope.deptId() != null) {
            wrapper.inSql(createByColumn, "SELECT id FROM sys_user WHERE dept_id = " + scope.deptId());
        }
    }
}
