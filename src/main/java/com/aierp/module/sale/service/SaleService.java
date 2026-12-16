package com.aierp.module.sale.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.common.money.TaxSplit;
import com.aierp.common.security.CurrentUser;
import com.aierp.common.security.DataScopeHelper;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.sale.dto.SalDeliverySaveReq;
import com.aierp.module.sale.dto.SalOrderSaveReq;
import com.aierp.module.sale.entity.SalDeliveryEntity;
import com.aierp.module.sale.entity.SalDeliveryItemEntity;
import com.aierp.module.sale.entity.SalOrderEntity;
import com.aierp.module.sale.entity.SalOrderItemEntity;
import com.aierp.module.sale.mapper.SalDeliveryItemMapper;
import com.aierp.module.sale.mapper.SalDeliveryMapper;
import com.aierp.module.sale.mapper.SalOrderItemMapper;
import com.aierp.module.sale.mapper.SalOrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SaleService {

    private final SalOrderMapper orderMapper;
    private final SalOrderItemMapper orderItemMapper;
    private final SalDeliveryMapper deliveryMapper;
    private final SalDeliveryItemMapper deliveryItemMapper;
    private final InventoryService inventoryService;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final DataScopeHelper dataScopeHelper;
    private final com.aierp.module.finance.service.FinanceService financeService;
    private final com.aierp.module.system.service.CustomFieldService customFieldService;

    public SaleService(SalOrderMapper orderMapper, SalOrderItemMapper orderItemMapper,
                       SalDeliveryMapper deliveryMapper, SalDeliveryItemMapper deliveryItemMapper,
                       InventoryService inventoryService, DocNoGenerator docNoGenerator,
                       EventPublisher eventPublisher, DataScopeHelper dataScopeHelper,
                       com.aierp.module.finance.service.FinanceService financeService,
                       com.aierp.module.system.service.CustomFieldService customFieldService) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.deliveryMapper = deliveryMapper;
        this.deliveryItemMapper = deliveryItemMapper;
        this.inventoryService = inventoryService;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.dataScopeHelper = dataScopeHelper;
        this.financeService = financeService;
        this.customFieldService = customFieldService;
    }

    public Page<SalOrderEntity> pageOrders(long page, long size, String status, Long customerId) {
        LambdaQueryWrapper<SalOrderEntity> wrapper = new LambdaQueryWrapper<SalOrderEntity>()
                .eq(status != null, SalOrderEntity::getStatus, status)
                .eq(customerId != null, SalOrderEntity::getCustomerId, customerId)
                .orderByDesc(SalOrderEntity::getId);
        applyOrderScope(wrapper);
        Page<SalOrderEntity> result = orderMapper.selectPage(new Page<>(page, size), wrapper);
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public SalOrderEntity getOrder(Long id) {
        LambdaQueryWrapper<SalOrderEntity> wrapper = new LambdaQueryWrapper<SalOrderEntity>()
                .eq(SalOrderEntity::getId, id);
        applyOrderScope(wrapper);
        SalOrderEntity order = orderMapper.selectOne(wrapper);
        if (order == null) {
            throw new BizException(404, "销售订单不存在");
        }
        fillExt(order);
        return order;
    }

    private void fillExt(SalOrderEntity order) {
        order.setExt(customFieldService.parseExt(order.getExtJson()));
    }

    public List<SalOrderItemEntity> getOrderItems(Long orderId) {
        getOrder(orderId);
        return orderItemMapper.selectList(new LambdaQueryWrapper<SalOrderItemEntity>()
                .eq(SalOrderItemEntity::getOrderId, orderId)
                .orderByAsc(SalOrderItemEntity::getLineNo));
    }

    @Transactional
    public Long createOrder(SalOrderSaveReq req) {
        SalOrderEntity order = new SalOrderEntity();
        order.setDocNo(docNoGenerator.next("SO"));
        order.setCustomerId(req.getCustomerId());
        order.setWarehouseId(req.getWarehouseId());
        order.setOrderDate(req.getOrderDate() == null ? LocalDate.now() : req.getOrderDate());
        order.setExpectDate(req.getExpectDate());
        order.setRemark(req.getRemark());
        order.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt("sale_order", req.getExt())));
        order.setStatus(DocStateMachine.DRAFT);
        order.setTotalAmount(BigDecimal.ZERO);
        orderMapper.insert(order);

        BigDecimal total = BigDecimal.ZERO;
        int lineNo = 1;
        for (SalOrderSaveReq.Item item : req.getItems()) {
            SalOrderItemEntity row = new SalOrderItemEntity();
            row.setOrderId(order.getId());
            row.setLineNo(lineNo++);
            row.setMaterialId(item.getMaterialId());
            row.setQty(item.getQty());
            row.setPrice(item.getPrice() == null ? BigDecimal.ZERO : item.getPrice());
            row.setAmount(row.getPrice().multiply(item.getQty()));
            row.setQtyDelivered(BigDecimal.ZERO);
            row.setRemark(item.getRemark());
            orderItemMapper.insert(row);
            total = total.add(row.getAmount());
        }
        order.setTotalAmount(total);
        BigDecimal[] split = TaxSplit.split(total, req.getTaxRate());
        order.setTaxRate(req.getTaxRate() == null ? BigDecimal.ZERO : req.getTaxRate());
        order.setNetAmount(split[0]);
        order.setTaxAmount(split[1]);
        orderMapper.updateById(order);
        eventPublisher.publish("sales", "order", order.getId(), "created",
                "销售订单 " + order.getDocNo() + " 已创建",
                Map.of("docNo", order.getDocNo(), "totalAmount", total));
        return order.getId();
    }

    @Transactional
    public void transition(Long orderId, String toStatus, Long operator) {
        SalOrderEntity order = getOrder(orderId);
        DocStateMachine.checkTransition(order.getStatus(), toStatus);
        order.setStatus(toStatus);
        orderMapper.updateById(order);
        String action = switch (toStatus) {
            case DocStateMachine.SUBMITTED -> "submitted";
            case DocStateMachine.APPROVED -> "approved";
            case DocStateMachine.CLOSED -> "closed";
            default -> toStatus;
        };
        eventPublisher.publish("sales", "order", orderId, action,
                "销售订单 " + order.getDocNo() + " 状态变更为 " + toStatus,
                Map.of("docNo", order.getDocNo(), "status", toStatus));
    }

    public Page<SalDeliveryEntity> pageDeliveries(long page, long size, String status) {
        LambdaQueryWrapper<SalDeliveryEntity> wrapper = new LambdaQueryWrapper<SalDeliveryEntity>()
                .eq(status != null, SalDeliveryEntity::getStatus, status)
                .orderByDesc(SalDeliveryEntity::getId);
        DataScopeHelper.DataScope scope = dataScopeHelper.resolve(CurrentUser.id());
        wrapper.inSql(SalDeliveryEntity::getOrderId, visibleOrderIdsSql(scope));
        return deliveryMapper.selectPage(new Page<>(page, size), wrapper);
    }

    public SalDeliveryEntity getDelivery(Long id) {
        LambdaQueryWrapper<SalDeliveryEntity> wrapper = new LambdaQueryWrapper<SalDeliveryEntity>()
                .eq(SalDeliveryEntity::getId, id);
        DataScopeHelper.DataScope scope = dataScopeHelper.resolve(CurrentUser.id());
        wrapper.inSql(SalDeliveryEntity::getOrderId, visibleOrderIdsSql(scope));
        SalDeliveryEntity delivery = deliveryMapper.selectOne(wrapper);
        if (delivery == null) {
            throw new BizException(404, "出库单不存在");
        }
        return delivery;
    }

    public List<SalDeliveryItemEntity> getDeliveryItems(Long deliveryId) {
        getDelivery(deliveryId);
        return deliveryItemMapper.selectList(new LambdaQueryWrapper<SalDeliveryItemEntity>()
                .eq(SalDeliveryItemEntity::getDeliveryId, deliveryId)
                .orderByAsc(SalDeliveryItemEntity::getOrderItemId));
    }

    @Transactional
    public Long createDelivery(SalDeliverySaveReq req) {
        SalOrderEntity order = getOrder(req.getOrderId());
        if (!DocStateMachine.APPROVED.equals(order.getStatus())
                && !DocStateMachine.POSTED.equals(order.getStatus())) {
            throw new BizException(409, "仅已审核的销售订单可出库，当前状态 " + order.getStatus());
        }
        Map<Long, SalOrderItemEntity> itemMap = getOrderItems(order.getId()).stream()
                .collect(Collectors.toMap(SalOrderItemEntity::getId, Function.identity()));

        SalDeliveryEntity delivery = new SalDeliveryEntity();
        delivery.setDocNo(docNoGenerator.next("SD"));
        delivery.setOrderId(order.getId());
        delivery.setCustomerId(order.getCustomerId());
        delivery.setWarehouseId(order.getWarehouseId());
        delivery.setDeliveryDate(req.getDeliveryDate() == null ? LocalDate.now() : req.getDeliveryDate());
        delivery.setRemark(req.getRemark());
        delivery.setStatus(DocStateMachine.APPROVED);
        deliveryMapper.insert(delivery);

        for (SalDeliverySaveReq.Item item : req.getItems()) {
            SalOrderItemEntity orderItem = itemMap.get(item.getOrderItemId());
            if (orderItem == null) {
                throw new BizException(400, "订单行不存在: " + item.getOrderItemId());
            }
            BigDecimal unsettled = orderItem.getQty().subtract(orderItem.getQtyDelivered());
            if (item.getQty().compareTo(unsettled) > 0) {
                throw new BizException(409, "出库数量超过订单未清量: 订单行 " + item.getOrderItemId()
                        + " 未清=" + unsettled + " 本次=" + item.getQty());
            }
            SalDeliveryItemEntity row = new SalDeliveryItemEntity();
            row.setDeliveryId(delivery.getId());
            row.setOrderItemId(orderItem.getId());
            row.setMaterialId(orderItem.getMaterialId());
            row.setQty(item.getQty());
            row.setPrice(orderItem.getPrice());
            deliveryItemMapper.insert(row);
        }
        eventPublisher.publish("sales", "delivery", delivery.getId(), "created",
                "销售出库单 " + delivery.getDocNo() + " 已创建",
                Map.of("docNo", delivery.getDocNo(), "orderId", order.getId()));
        return delivery.getId();
    }

    /**
     * 出库过账：扣减现存量（现存量不足拒绝）+ 移动平均成本结转 + 更新订单执行量 + 事件
     */
    @Transactional
    public void postDelivery(Long deliveryId, Long operator) {
        SalDeliveryEntity delivery = getDeliveryForUpdate(deliveryId);
        DocStateMachine.checkTransition(delivery.getStatus(), DocStateMachine.POSTED);

        List<SalDeliveryItemEntity> items = deliveryItemMapper.selectList(
                new LambdaQueryWrapper<SalDeliveryItemEntity>()
                        .eq(SalDeliveryItemEntity::getDeliveryId, deliveryId)
                        .orderByAsc(SalDeliveryItemEntity::getOrderItemId));
        Map<Long, BigDecimal> postingQtyByOrderItem = new TreeMap<>();
        for (SalDeliveryItemEntity item : items) {
            postingQtyByOrderItem.merge(item.getOrderItemId(), item.getQty(), BigDecimal::add);
        }
        Map<Long, SalOrderItemEntity> orderItemsById = new LinkedHashMap<>();
        for (Entry<Long, BigDecimal> entry : postingQtyByOrderItem.entrySet()) {
            SalOrderItemEntity orderItem = orderItemMapper.selectOne(
                    new LambdaQueryWrapper<SalOrderItemEntity>()
                            .eq(SalOrderItemEntity::getId, entry.getKey())
                            .last("FOR UPDATE"));
            if (orderItem == null) {
                throw new BizException(409, "销售订单行不存在或已删除: " + entry.getKey());
            }
            BigDecimal unsettled = orderItem.getQty().subtract(orderItem.getQtyDelivered());
            if (entry.getValue().compareTo(unsettled) > 0) {
                throw new BizException(409, "出库数量超过订单未清量: 订单行 " + entry.getKey()
                        + " 未清=" + unsettled + " 本次累计=" + entry.getValue());
            }
            orderItemsById.put(entry.getKey(), orderItem);
        }
        for (SalDeliveryItemEntity item : items) {
            BigDecimal unitCost = inventoryService.stockOut(delivery.getWarehouseId(),
                    item.getMaterialId(), item.getQty(), "delivery", delivery.getId(), operator);
            item.setUnitCost(unitCost);
            item.setTotalCost(unitCost.multiply(item.getQty()).setScale(2, RoundingMode.HALF_UP));
            deliveryItemMapper.updateById(item);
        }
        for (Entry<Long, BigDecimal> entry : postingQtyByOrderItem.entrySet()) {
            SalOrderItemEntity orderItem = orderItemsById.get(entry.getKey());
            orderItem.setQtyDelivered(orderItem.getQtyDelivered().add(entry.getValue()));
            orderItemMapper.updateById(orderItem);
        }
        delivery.setStatus(DocStateMachine.POSTED);
        deliveryMapper.updateById(delivery);
        financeService.createReceivableFromDelivery(delivery, items, operator);
        eventPublisher.publish("sales", "delivery", deliveryId, "posted",
                "销售出库单 " + delivery.getDocNo() + " 已过账",
                Map.of("docNo", delivery.getDocNo(), "itemCount", items.size()));
        eventPublisher.publish("inventory", "stock", deliveryId, "stock_changed",
                "销售出库导致现存量变化",
                Map.of("docNo", delivery.getDocNo(), "direction", "out"));
    }

    private void applyOrderScope(LambdaQueryWrapper<SalOrderEntity> wrapper) {
        DataScopeHelper.DataScope scope = dataScopeHelper.resolve(CurrentUser.id());
        if (scope.scope() == 1) {
            return;
        }
        if (scope.scope() == 2) {
            if (scope.deptId() == null) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.inSql(SalOrderEntity::getCreateBy,
                        "SELECT id FROM sys_user WHERE dept_id = " + scope.deptId() + " AND is_deleted = 0");
            }
            return;
        }
        if (scope.userId() == null) {
            wrapper.apply("1 = 0");
        } else {
            wrapper.eq(SalOrderEntity::getCreateBy, scope.userId());
        }
    }

    private SalDeliveryEntity getDeliveryForUpdate(Long id) {
        LambdaQueryWrapper<SalDeliveryEntity> wrapper = new LambdaQueryWrapper<SalDeliveryEntity>()
                .eq(SalDeliveryEntity::getId, id);
        DataScopeHelper.DataScope scope = dataScopeHelper.resolve(CurrentUser.id());
        wrapper.inSql(SalDeliveryEntity::getOrderId, visibleOrderIdsSql(scope))
                .last("FOR UPDATE");
        SalDeliveryEntity delivery = deliveryMapper.selectOne(wrapper);
        if (delivery == null) {
            throw new BizException(404, "出库单不存在");
        }
        return delivery;
    }

    private String visibleOrderIdsSql(DataScopeHelper.DataScope scope) {
        if (scope.scope() == 1) {
            return "SELECT id FROM sal_order WHERE is_deleted = 0";
        }
        if (scope.scope() == 2) {
            if (scope.deptId() == null) {
                return "SELECT id FROM sal_order WHERE 1 = 0";
            }
            return "SELECT id FROM sal_order WHERE create_by IN (SELECT id FROM sys_user WHERE dept_id = "
                    + scope.deptId() + " AND is_deleted = 0) AND is_deleted = 0";
        }
        if (scope.userId() == null) {
            return "SELECT id FROM sal_order WHERE 1 = 0";
        }
        return "SELECT id FROM sal_order WHERE create_by = " + scope.userId() + " AND is_deleted = 0";
    }
}
