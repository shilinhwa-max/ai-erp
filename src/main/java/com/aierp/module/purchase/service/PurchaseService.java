package com.aierp.module.purchase.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.common.money.TaxSplit;
import com.aierp.common.security.CurrentUser;
import com.aierp.common.security.DataScopeHelper;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.purchase.dto.PurOrderSaveReq;
import com.aierp.module.purchase.dto.PurReceiptSaveReq;
import com.aierp.module.purchase.entity.PurOrderEntity;
import com.aierp.module.purchase.entity.PurOrderItemEntity;
import com.aierp.module.purchase.entity.PurReceiptEntity;
import com.aierp.module.purchase.entity.PurReceiptItemEntity;
import com.aierp.module.purchase.mapper.PurOrderItemMapper;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import com.aierp.module.purchase.mapper.PurReceiptItemMapper;
import com.aierp.module.purchase.mapper.PurReceiptMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PurchaseService {

    private final PurOrderMapper orderMapper;
    private final PurOrderItemMapper orderItemMapper;
    private final PurReceiptMapper receiptMapper;
    private final PurReceiptItemMapper receiptItemMapper;
    private final MaterialMapper materialMapper;
    private final InventoryService inventoryService;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;
    private final DataScopeHelper dataScopeHelper;
    private final com.aierp.module.finance.service.FinanceService financeService;
    private final com.aierp.module.system.service.CustomFieldService customFieldService;

    public PurchaseService(PurOrderMapper orderMapper, PurOrderItemMapper orderItemMapper,
                           PurReceiptMapper receiptMapper, PurReceiptItemMapper receiptItemMapper,
                           MaterialMapper materialMapper, InventoryService inventoryService,
                           DocNoGenerator docNoGenerator, EventPublisher eventPublisher,
                           DataScopeHelper dataScopeHelper,
                           com.aierp.module.finance.service.FinanceService financeService,
                           com.aierp.module.system.service.CustomFieldService customFieldService) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.receiptMapper = receiptMapper;
        this.receiptItemMapper = receiptItemMapper;
        this.materialMapper = materialMapper;
        this.inventoryService = inventoryService;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
        this.dataScopeHelper = dataScopeHelper;
        this.financeService = financeService;
        this.customFieldService = customFieldService;
    }

    public Page<PurOrderEntity> pageOrders(long page, long size, String status, Long supplierId) {
        LambdaQueryWrapper<PurOrderEntity> wrapper = new LambdaQueryWrapper<PurOrderEntity>()
                .eq(status != null, PurOrderEntity::getStatus, status)
                .eq(supplierId != null, PurOrderEntity::getSupplierId, supplierId)
                .orderByDesc(PurOrderEntity::getId);
        applyOrderScope(wrapper);
        Page<PurOrderEntity> result = orderMapper.selectPage(new Page<>(page, size), wrapper);
        result.getRecords().forEach(this::fillExt);
        return result;
    }

    public PurOrderEntity getOrder(Long id) {
        LambdaQueryWrapper<PurOrderEntity> wrapper = new LambdaQueryWrapper<PurOrderEntity>()
                .eq(PurOrderEntity::getId, id);
        applyOrderScope(wrapper);
        PurOrderEntity order = orderMapper.selectOne(wrapper);
        if (order == null) {
            throw new BizException(404, "采购订单不存在");
        }
        fillExt(order);
        return order;
    }

    private void fillExt(PurOrderEntity order) {
        order.setExt(customFieldService.parseExt(order.getExtJson()));
    }

    public List<PurOrderItemEntity> getOrderItems(Long orderId) {
        getOrder(orderId);
        return orderItemMapper.selectList(new LambdaQueryWrapper<PurOrderItemEntity>()
                .eq(PurOrderItemEntity::getOrderId, orderId)
                .orderByAsc(PurOrderItemEntity::getLineNo));
    }

    @Transactional
    public Long createOrder(PurOrderSaveReq req) {
        PurOrderEntity order = new PurOrderEntity();
        order.setDocNo(docNoGenerator.next("PO"));
        order.setSupplierId(req.getSupplierId());
        order.setWarehouseId(req.getWarehouseId());
        order.setOrderDate(req.getOrderDate() == null ? LocalDate.now() : req.getOrderDate());
        order.setExpectDate(req.getExpectDate());
        order.setRemark(req.getRemark());
        order.setExtJson(customFieldService.serializeExt(
                customFieldService.validateAndNormalizeExt("purchase_order", req.getExt())));
        order.setStatus(DocStateMachine.DRAFT);
        order.setTotalAmount(BigDecimal.ZERO);
        orderMapper.insert(order);

        BigDecimal total = BigDecimal.ZERO;
        int lineNo = 1;
        for (PurOrderSaveReq.Item item : req.getItems()) {
            PurOrderItemEntity row = new PurOrderItemEntity();
            row.setOrderId(order.getId());
            row.setLineNo(lineNo++);
            row.setMaterialId(item.getMaterialId());
            row.setQty(item.getQty());
            row.setPrice(item.getPrice() == null ? BigDecimal.ZERO : item.getPrice());
            row.setAmount(row.getPrice().multiply(item.getQty()));
            row.setQtyReceived(BigDecimal.ZERO);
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
        eventPublisher.publish("purchase", "order", order.getId(), "created",
                "采购订单 " + order.getDocNo() + " 已创建",
                Map.of("docNo", order.getDocNo(), "totalAmount", total));
        return order.getId();
    }

    @Transactional
    public void transition(Long orderId, String toStatus, Long operator) {
        PurOrderEntity order = getOrder(orderId);
        DocStateMachine.checkTransition(order.getStatus(), toStatus);
        order.setStatus(toStatus);
        orderMapper.updateById(order);
        String action = switch (toStatus) {
            case DocStateMachine.SUBMITTED -> "submitted";
            case DocStateMachine.APPROVED -> "approved";
            case DocStateMachine.CLOSED -> "closed";
            default -> toStatus;
        };
        eventPublisher.publish("purchase", "order", orderId, action,
                "采购订单 " + order.getDocNo() + " 状态变更为 " + toStatus,
                Map.of("docNo", order.getDocNo(), "status", toStatus));
    }

    public Page<PurReceiptEntity> pageReceipts(long page, long size, String status) {
        LambdaQueryWrapper<PurReceiptEntity> wrapper = new LambdaQueryWrapper<PurReceiptEntity>()
                .eq(status != null, PurReceiptEntity::getStatus, status)
                .orderByDesc(PurReceiptEntity::getId);
        DataScopeHelper.DataScope scope = dataScopeHelper.resolve(CurrentUser.id());
        wrapper.inSql(PurReceiptEntity::getOrderId, visibleOrderIdsSql(scope));
        return receiptMapper.selectPage(new Page<>(page, size), wrapper);
    }

    public PurReceiptEntity getReceipt(Long id) {
        LambdaQueryWrapper<PurReceiptEntity> wrapper = new LambdaQueryWrapper<PurReceiptEntity>()
                .eq(PurReceiptEntity::getId, id);
        DataScopeHelper.DataScope scope = dataScopeHelper.resolve(CurrentUser.id());
        wrapper.inSql(PurReceiptEntity::getOrderId, visibleOrderIdsSql(scope));
        PurReceiptEntity receipt = receiptMapper.selectOne(wrapper);
        if (receipt == null) {
            throw new BizException(404, "入库单不存在");
        }
        return receipt;
    }

    public List<PurReceiptItemEntity> getReceiptItems(Long receiptId) {
        getReceipt(receiptId);
        return receiptItemMapper.selectList(new LambdaQueryWrapper<PurReceiptItemEntity>()
                .eq(PurReceiptItemEntity::getReceiptId, receiptId)
                .orderByAsc(PurReceiptItemEntity::getOrderItemId));
    }

    /**
     * 从已审核采购订单创建入库单（draft）
     */
    @Transactional
    public Long createReceipt(PurReceiptSaveReq req) {
        PurOrderEntity order = getOrder(req.getOrderId());
        if (!DocStateMachine.APPROVED.equals(order.getStatus())
                && !DocStateMachine.POSTED.equals(order.getStatus())) {
            throw new BizException(409, "仅已审核的采购订单可入库，当前状态 " + order.getStatus());
        }
        Map<Long, PurOrderItemEntity> itemMap = getOrderItems(order.getId()).stream()
                .collect(Collectors.toMap(PurOrderItemEntity::getId, Function.identity()));

        PurReceiptEntity receipt = new PurReceiptEntity();
        receipt.setDocNo(docNoGenerator.next("PR"));
        receipt.setOrderId(order.getId());
        receipt.setSupplierId(order.getSupplierId());
        receipt.setWarehouseId(order.getWarehouseId());
        receipt.setReceiptDate(req.getReceiptDate() == null ? LocalDate.now() : req.getReceiptDate());
        receipt.setRemark(req.getRemark());
        receipt.setStatus(DocStateMachine.APPROVED);
        receiptMapper.insert(receipt);

        for (PurReceiptSaveReq.Item item : req.getItems()) {
            PurOrderItemEntity orderItem = itemMap.get(item.getOrderItemId());
            if (orderItem == null) {
                throw new BizException(400, "订单行不存在: " + item.getOrderItemId());
            }
            BigDecimal unsettled = orderItem.getQty().subtract(orderItem.getQtyReceived());
            if (item.getQty().compareTo(unsettled) > 0) {
                throw new BizException(409, "入库数量超过订单未清量: 订单行 " + item.getOrderItemId()
                        + " 未清=" + unsettled + " 本次=" + item.getQty());
            }
            PurReceiptItemEntity row = new PurReceiptItemEntity();
            row.setReceiptId(receipt.getId());
            row.setOrderItemId(orderItem.getId());
            row.setMaterialId(orderItem.getMaterialId());
            row.setQty(item.getQty());
            row.setPrice(item.getPrice() == null ? orderItem.getPrice() : item.getPrice());
            receiptItemMapper.insert(row);
        }
        eventPublisher.publish("purchase", "receipt", receipt.getId(), "created",
                "采购入库单 " + receipt.getDocNo() + " 已创建",
                Map.of("docNo", receipt.getDocNo(), "orderId", order.getId()));
        return receipt.getId();
    }

    /**
     * 入库单审核并过账：增加现存量 + 移动平均 + 更新订单执行量 + 事件
     */
    @Transactional
    public void postReceipt(Long receiptId, Long operator) {
        PurReceiptEntity receipt = getReceiptForUpdate(receiptId);
        DocStateMachine.checkTransition(receipt.getStatus(), DocStateMachine.POSTED);

        List<PurReceiptItemEntity> items = receiptItemMapper.selectList(
                new LambdaQueryWrapper<PurReceiptItemEntity>()
                        .eq(PurReceiptItemEntity::getReceiptId, receiptId)
                        .orderByAsc(PurReceiptItemEntity::getOrderItemId));
        Map<Long, BigDecimal> postingQtyByOrderItem = new TreeMap<>();
        for (PurReceiptItemEntity item : items) {
            postingQtyByOrderItem.merge(item.getOrderItemId(), item.getQty(), BigDecimal::add);
        }
        Map<Long, PurOrderItemEntity> orderItemsById = new LinkedHashMap<>();
        for (Entry<Long, BigDecimal> entry : postingQtyByOrderItem.entrySet()) {
            PurOrderItemEntity orderItem = orderItemMapper.selectOne(
                    new LambdaQueryWrapper<PurOrderItemEntity>()
                            .eq(PurOrderItemEntity::getId, entry.getKey())
                            .last("FOR UPDATE"));
            if (orderItem == null) {
                throw new BizException(409, "采购订单行不存在或已删除: " + entry.getKey());
            }
            BigDecimal unsettled = orderItem.getQty().subtract(orderItem.getQtyReceived());
            if (entry.getValue().compareTo(unsettled) > 0) {
                throw new BizException(409, "入库数量超过订单未清量: 订单行 " + entry.getKey()
                        + " 未清=" + unsettled + " 本次累计=" + entry.getValue());
            }
            orderItemsById.put(entry.getKey(), orderItem);
        }
        for (PurReceiptItemEntity item : items) {
            inventoryService.stockIn(receipt.getWarehouseId(), item.getMaterialId(),
                    item.getQty(), item.getPrice(), "receipt", receipt.getId(), operator);
        }
        for (Entry<Long, BigDecimal> entry : postingQtyByOrderItem.entrySet()) {
            PurOrderItemEntity orderItem = orderItemsById.get(entry.getKey());
            orderItem.setQtyReceived(orderItem.getQtyReceived().add(entry.getValue()));
            orderItemMapper.updateById(orderItem);
        }
        receipt.setStatus(DocStateMachine.POSTED);
        receiptMapper.updateById(receipt);
        financeService.createPayableFromReceipt(receipt, items, operator);
        eventPublisher.publish("purchase", "receipt", receiptId, "posted",
                "采购入库单 " + receipt.getDocNo() + " 已过账",
                Map.of("docNo", receipt.getDocNo(), "itemCount", items.size()));
        eventPublisher.publish("inventory", "stock", receipt.getId(), "stock_changed",
                "采购入库导致现存量变化",
                Map.of("docNo", receipt.getDocNo(), "direction", "in"));
    }

    private void applyOrderScope(LambdaQueryWrapper<PurOrderEntity> wrapper) {
        DataScopeHelper.DataScope scope = dataScopeHelper.resolve(CurrentUser.id());
        if (scope.scope() == 1) {
            return;
        }
        if (scope.scope() == 2) {
            if (scope.deptId() == null) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.inSql(PurOrderEntity::getCreateBy,
                        "SELECT id FROM sys_user WHERE dept_id = " + scope.deptId() + " AND is_deleted = 0");
            }
            return;
        }
        if (scope.userId() == null) {
            wrapper.apply("1 = 0");
        } else {
            wrapper.eq(PurOrderEntity::getCreateBy, scope.userId());
        }
    }

    private PurReceiptEntity getReceiptForUpdate(Long id) {
        LambdaQueryWrapper<PurReceiptEntity> wrapper = new LambdaQueryWrapper<PurReceiptEntity>()
                .eq(PurReceiptEntity::getId, id);
        DataScopeHelper.DataScope scope = dataScopeHelper.resolve(CurrentUser.id());
        wrapper.inSql(PurReceiptEntity::getOrderId, visibleOrderIdsSql(scope))
                .last("FOR UPDATE");
        PurReceiptEntity receipt = receiptMapper.selectOne(wrapper);
        if (receipt == null) {
            throw new BizException(404, "入库单不存在");
        }
        return receipt;
    }

    private String visibleOrderIdsSql(DataScopeHelper.DataScope scope) {
        if (scope.scope() == 1) {
            return "SELECT id FROM pur_order WHERE is_deleted = 0";
        }
        if (scope.scope() == 2) {
            if (scope.deptId() == null) {
                return "SELECT id FROM pur_order WHERE 1 = 0";
            }
            return "SELECT id FROM pur_order WHERE create_by IN (SELECT id FROM sys_user WHERE dept_id = "
                    + scope.deptId() + " AND is_deleted = 0) AND is_deleted = 0";
        }
        if (scope.userId() == null) {
            return "SELECT id FROM pur_order WHERE 1 = 0";
        }
        return "SELECT id FROM pur_order WHERE create_by = " + scope.userId() + " AND is_deleted = 0";
    }
}
