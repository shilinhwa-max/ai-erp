package com.aierp.module.finance.service;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.base.entity.CustomerEntity;
import com.aierp.module.base.entity.SupplierEntity;
import com.aierp.module.base.mapper.CustomerMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.finance.dto.FinPaymentSaveReq;
import com.aierp.module.finance.dto.FinReceiptSaveReq;
import com.aierp.module.finance.entity.FinPayableEntity;
import com.aierp.module.finance.entity.FinPaymentEntity;
import com.aierp.module.finance.entity.FinPaymentItemEntity;
import com.aierp.module.finance.entity.FinReceiptEntity;
import com.aierp.module.finance.entity.FinReceiptItemEntity;
import com.aierp.module.finance.entity.FinReceivableEntity;
import com.aierp.module.finance.mapper.FinPayableMapper;
import com.aierp.module.finance.mapper.FinPaymentItemMapper;
import com.aierp.module.finance.mapper.FinPaymentMapper;
import com.aierp.module.finance.mapper.FinReceiptItemMapper;
import com.aierp.module.finance.mapper.FinReceiptMapper;
import com.aierp.module.finance.mapper.FinReceivableMapper;
import com.aierp.module.purchase.entity.PurReceiptEntity;
import com.aierp.module.purchase.entity.PurReceiptItemEntity;
import com.aierp.module.sale.entity.SalDeliveryEntity;
import com.aierp.module.sale.entity.SalDeliveryItemEntity;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 财务服务：
 * - 出入库过账自动生成应收/应付（账期=客户 credit_days / 供应商 payment_days）
 * - 收款/付款单：draft → approved → posted（过账时核销，更新应收/应付 settled_amount 与状态）
 */
@Service
public class FinanceService {

    private final FinReceivableMapper receivableMapper;
    private final FinReceiptMapper receiptMapper;
    private final FinReceiptItemMapper receiptItemMapper;
    private final FinPayableMapper payableMapper;
    private final FinPaymentMapper paymentMapper;
    private final FinPaymentItemMapper paymentItemMapper;
    private final CustomerMapper customerMapper;
    private final SupplierMapper supplierMapper;
    private final DocNoGenerator docNoGenerator;
    private final EventPublisher eventPublisher;

    public FinanceService(FinReceivableMapper receivableMapper, FinReceiptMapper receiptMapper,
                          FinReceiptItemMapper receiptItemMapper, FinPayableMapper payableMapper,
                          FinPaymentMapper paymentMapper, FinPaymentItemMapper paymentItemMapper,
                          CustomerMapper customerMapper, SupplierMapper supplierMapper,
                          DocNoGenerator docNoGenerator, EventPublisher eventPublisher) {
        this.receivableMapper = receivableMapper;
        this.receiptMapper = receiptMapper;
        this.receiptItemMapper = receiptItemMapper;
        this.payableMapper = payableMapper;
        this.paymentMapper = paymentMapper;
        this.paymentItemMapper = paymentItemMapper;
        this.customerMapper = customerMapper;
        this.supplierMapper = supplierMapper;
        this.docNoGenerator = docNoGenerator;
        this.eventPublisher = eventPublisher;
    }

    /** 销售出库过账后调用：生成应收单 */
    @Transactional
    public FinReceivableEntity createReceivableFromDelivery(SalDeliveryEntity delivery,
                                                            List<SalDeliveryItemEntity> items, Long operator) {
        BigDecimal total = items.stream()
                .map(i -> i.getPrice().multiply(i.getQty()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, java.math.RoundingMode.HALF_UP);
        CustomerEntity customer = customerMapper.selectById(delivery.getCustomerId());
        int creditDays = customer == null ? 0 : (customer.getCreditDays() == null ? 0 : customer.getCreditDays());

        FinReceivableEntity ar = new FinReceivableEntity();
        ar.setDocNo(docNoGenerator.next("AR"));
        ar.setCustomerId(delivery.getCustomerId());
        ar.setSourceType("delivery");
        ar.setSourceDocId(delivery.getId());
        ar.setAmount(total);
        ar.setSettledAmount(BigDecimal.ZERO);
        ar.setDueDate(delivery.getDeliveryDate().plusDays(creditDays));
        ar.setStatus("open");
        ar.setRemark("来源出库单 " + delivery.getDocNo());
        receivableMapper.insert(ar);
        eventPublisher.publish("finance", "receivable", ar.getId(), "created",
                "应收单 " + ar.getDocNo() + " 已生成（客户 " + (customer == null ? delivery.getCustomerId() : customer.getName()) + "）",
                Map.of("docNo", ar.getDocNo(), "amount", total, "dueDate", ar.getDueDate().toString()));
        return ar;
    }

    /** 采购入库过账后调用：生成应付单 */
    @Transactional
    public FinPayableEntity createPayableFromReceipt(PurReceiptEntity receipt,
                                                     List<PurReceiptItemEntity> items, Long operator) {
        BigDecimal total = items.stream()
                .map(i -> i.getPrice().multiply(i.getQty()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, java.math.RoundingMode.HALF_UP);
        SupplierEntity supplier = supplierMapper.selectById(receipt.getSupplierId());
        int payDays = supplier == null ? 0 : (supplier.getPaymentDays() == null ? 0 : supplier.getPaymentDays());

        FinPayableEntity ap = new FinPayableEntity();
        ap.setDocNo(docNoGenerator.next("AP"));
        ap.setSupplierId(receipt.getSupplierId());
        ap.setSourceType("receipt");
        ap.setSourceDocId(receipt.getId());
        ap.setAmount(total);
        ap.setSettledAmount(BigDecimal.ZERO);
        ap.setDueDate(receipt.getReceiptDate().plusDays(payDays));
        ap.setStatus("open");
        ap.setRemark("来源入库单 " + receipt.getDocNo());
        payableMapper.insert(ap);
        eventPublisher.publish("finance", "payable", ap.getId(), "created",
                "应付单 " + ap.getDocNo() + " 已生成（供应商 " + (supplier == null ? receipt.getSupplierId() : supplier.getName()) + "）",
                Map.of("docNo", ap.getDocNo(), "amount", total, "dueDate", ap.getDueDate().toString()));
        return ap;
    }

    // ============ 应收 ============

    public Page<FinReceivableEntity> pageReceivables(long page, long size, String status, Long customerId) {
        return receivableMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<FinReceivableEntity>()
                        .eq(status != null, FinReceivableEntity::getStatus, status)
                        .eq(customerId != null, FinReceivableEntity::getCustomerId, customerId)
                        .orderByDesc(FinReceivableEntity::getId));
    }

    /** 超期应收：due_date < today 且未结清 */
    public List<FinReceivableEntity> overdueReceivables(Long customerId) {
        return receivableMapper.selectList(new LambdaQueryWrapper<FinReceivableEntity>()
                .in(FinReceivableEntity::getStatus, "open", "partial")
                .lt(FinReceivableEntity::getDueDate, LocalDate.now())
                .eq(customerId != null, FinReceivableEntity::getCustomerId, customerId)
                .orderByAsc(FinReceivableEntity::getDueDate));
    }

    // ============ 收款 ============

    public Page<FinReceiptEntity> pageReceipts(long page, long size, String status) {
        return receiptMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<FinReceiptEntity>()
                        .eq(status != null, FinReceiptEntity::getStatus, status)
                        .orderByDesc(FinReceiptEntity::getId));
    }

    public List<FinReceiptItemEntity> getReceiptItems(Long receiptId) {
        return receiptItemMapper.selectList(new LambdaQueryWrapper<FinReceiptItemEntity>()
                .eq(FinReceiptItemEntity::getReceiptId, receiptId));
    }

    @Transactional
    public Long createReceipt(FinReceiptSaveReq req) {
        FinReceiptEntity r = new FinReceiptEntity();
        r.setDocNo(docNoGenerator.next("RC"));
        r.setCustomerId(req.getCustomerId());
        r.setAmount(req.getAmount());
        r.setReceivedDate(req.getReceivedDate() == null ? LocalDate.now() : req.getReceivedDate());
        r.setBank(req.getBank());
        r.setRemark(req.getRemark());
        r.setStatus(DocStateMachine.DRAFT);
        receiptMapper.insert(r);
        if (req.getItems() != null) {
            for (FinReceiptSaveReq.Item item : req.getItems()) {
                FinReceivableEntity ar = receivableMapper.selectById(item.getReceivableId());
                if (ar == null) {
                    throw new BizException(404, "应收单不存在: " + item.getReceivableId());
                }
                if (!ar.getCustomerId().equals(req.getCustomerId())) {
                    throw new BizException(400, "应收单客户不一致: " + ar.getDocNo());
                }
                BigDecimal unsettled = ar.getAmount().subtract(ar.getSettledAmount());
                if (item.getAmount().compareTo(unsettled) > 0) {
                    throw new BizException(400, "核销金额超过应收未清余额（" + ar.getDocNo() + " 未清 " + unsettled + "）");
                }
                FinReceiptItemEntity ri = new FinReceiptItemEntity();
                ri.setReceiptId(r.getId());
                ri.setReceivableId(ar.getId());
                ri.setAmount(item.getAmount());
                receiptItemMapper.insert(ri);
            }
        }
        eventPublisher.publish("finance", "receipt", r.getId(), "created",
                "收款单 " + r.getDocNo() + " 已创建（草稿）", Map.of("docNo", r.getDocNo(), "amount", req.getAmount()));
        return r.getId();
    }

    @Transactional
    public void transitionReceipt(Long id, String toStatus, Long operator) {
        FinReceiptEntity r = receiptMapper.selectById(id);
        if (r == null) {
            throw new BizException(404, "收款单不存在");
        }
        DocStateMachine.checkTransition(r.getStatus(), toStatus);
        r.setStatus(toStatus);
        receiptMapper.updateById(r);
        eventPublisher.publish("finance", "receipt", id, toStatus,
                "收款单 " + r.getDocNo() + " 状态变更为 " + toStatus, Map.of("docNo", r.getDocNo(), "status", toStatus));
    }

    /** 收款过账：draft→approved→posted（若已 approved 则直接 posted）+ 核销应收 */
    @Transactional
    public void postReceipt(Long id, Long operator) {
        FinReceiptEntity r = receiptMapper.selectById(id);
        if (r == null) {
            throw new BizException(404, "收款单不存在");
        }
        if (DocStateMachine.POSTED.equals(r.getStatus()) || DocStateMachine.CLOSED.equals(r.getStatus())) {
            DocStateMachine.checkTransition(r.getStatus(), DocStateMachine.POSTED);
        }
        if (DocStateMachine.DRAFT.equals(r.getStatus())) {
            DocStateMachine.checkTransition(r.getStatus(), DocStateMachine.SUBMITTED);
            r.setStatus(DocStateMachine.SUBMITTED);
            receiptMapper.updateById(r);
        }
        if (DocStateMachine.SUBMITTED.equals(r.getStatus())) {
            DocStateMachine.checkTransition(r.getStatus(), DocStateMachine.APPROVED);
            r.setStatus(DocStateMachine.APPROVED);
            receiptMapper.updateById(r);
        }

        List<FinReceiptItemEntity> items = getReceiptItems(id);
        for (FinReceiptItemEntity item : items) {
            FinReceivableEntity ar = receivableMapper.selectById(item.getReceivableId());
            if (ar == null) {
                throw new BizException(404, "应收单不存在: " + item.getReceivableId());
            }
            int updated = receivableMapper.applySettlement(ar.getId(), item.getAmount());
            if (updated == 0) {
                throw new BizException(409, "核销失败：应收单 " + ar.getDocNo()
                        + " 已关闭/已结清，或核销金额超出未清余额（并发冲突请重试）");
            }
            ar.setSettledAmount(ar.getSettledAmount().add(item.getAmount()));
            int cmp = ar.getSettledAmount().compareTo(ar.getAmount());
            ar.setStatus(cmp >= 0 ? "settled" : "partial");
        }
        DocStateMachine.checkTransition(r.getStatus(), DocStateMachine.POSTED);
        r.setStatus(DocStateMachine.POSTED);
        receiptMapper.updateById(r);
        eventPublisher.publish("finance", "receipt", id, "posted",
                "收款单 " + r.getDocNo() + " 已过账，核销 " + items.size() + " 笔应收",
                Map.of("docNo", r.getDocNo(), "itemCount", items.size()));
    }

    // ============ 应付 ============

    public Page<FinPayableEntity> pagePayables(long page, long size, String status, Long supplierId) {
        return payableMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<FinPayableEntity>()
                        .eq(status != null, FinPayableEntity::getStatus, status)
                        .eq(supplierId != null, FinPayableEntity::getSupplierId, supplierId)
                        .orderByDesc(FinPayableEntity::getId));
    }

    public List<FinPayableEntity> overduePayables(Long supplierId) {
        return payableMapper.selectList(new LambdaQueryWrapper<FinPayableEntity>()
                .in(FinPayableEntity::getStatus, "open", "partial")
                .lt(FinPayableEntity::getDueDate, LocalDate.now())
                .eq(supplierId != null, FinPayableEntity::getSupplierId, supplierId)
                .orderByAsc(FinPayableEntity::getDueDate));
    }

    // ============ 付款 ============

    public Page<FinPaymentEntity> pagePayments(long page, long size, String status) {
        return paymentMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<FinPaymentEntity>()
                        .eq(status != null, FinPaymentEntity::getStatus, status)
                        .orderByDesc(FinPaymentEntity::getId));
    }

    public List<FinPaymentItemEntity> getPaymentItems(Long paymentId) {
        return paymentItemMapper.selectList(new LambdaQueryWrapper<FinPaymentItemEntity>()
                .eq(FinPaymentItemEntity::getPaymentId, paymentId));
    }

    @Transactional
    public Long createPayment(FinPaymentSaveReq req) {
        FinPaymentEntity p = new FinPaymentEntity();
        p.setDocNo(docNoGenerator.next("PY"));
        p.setSupplierId(req.getSupplierId());
        p.setAmount(req.getAmount());
        p.setPaidDate(req.getPaidDate() == null ? LocalDate.now() : req.getPaidDate());
        p.setBank(req.getBank());
        p.setRemark(req.getRemark());
        p.setStatus(DocStateMachine.DRAFT);
        paymentMapper.insert(p);
        if (req.getItems() != null) {
            for (FinPaymentSaveReq.Item item : req.getItems()) {
                FinPayableEntity ap = payableMapper.selectById(item.getPayableId());
                if (ap == null) {
                    throw new BizException(404, "应付单不存在: " + item.getPayableId());
                }
                if (!ap.getSupplierId().equals(req.getSupplierId())) {
                    throw new BizException(400, "应付单供应商不一致: " + ap.getDocNo());
                }
                BigDecimal unsettled = ap.getAmount().subtract(ap.getSettledAmount());
                if (item.getAmount().compareTo(unsettled) > 0) {
                    throw new BizException(400, "核销金额超过应付未清余额（" + ap.getDocNo() + " 未清 " + unsettled + "）");
                }
                FinPaymentItemEntity pi = new FinPaymentItemEntity();
                pi.setPaymentId(p.getId());
                pi.setPayableId(ap.getId());
                pi.setAmount(item.getAmount());
                paymentItemMapper.insert(pi);
            }
        }
        eventPublisher.publish("finance", "payment", p.getId(), "created",
                "付款单 " + p.getDocNo() + " 已创建（草稿）", Map.of("docNo", p.getDocNo(), "amount", req.getAmount()));
        return p.getId();
    }

    @Transactional
    public void transitionPayment(Long id, String toStatus, Long operator) {
        FinPaymentEntity p = paymentMapper.selectById(id);
        if (p == null) {
            throw new BizException(404, "付款单不存在");
        }
        DocStateMachine.checkTransition(p.getStatus(), toStatus);
        p.setStatus(toStatus);
        paymentMapper.updateById(p);
        eventPublisher.publish("finance", "payment", id, toStatus,
                "付款单 " + p.getDocNo() + " 状态变更为 " + toStatus, Map.of("docNo", p.getDocNo(), "status", toStatus));
    }

    @Transactional
    public void postPayment(Long id, Long operator) {
        FinPaymentEntity p = paymentMapper.selectById(id);
        if (p == null) {
            throw new BizException(404, "付款单不存在");
        }
        if (DocStateMachine.POSTED.equals(p.getStatus()) || DocStateMachine.CLOSED.equals(p.getStatus())) {
            DocStateMachine.checkTransition(p.getStatus(), DocStateMachine.POSTED);
        }
        if (DocStateMachine.DRAFT.equals(p.getStatus())) {
            DocStateMachine.checkTransition(p.getStatus(), DocStateMachine.SUBMITTED);
            p.setStatus(DocStateMachine.SUBMITTED);
            paymentMapper.updateById(p);
        }
        if (DocStateMachine.SUBMITTED.equals(p.getStatus())) {
            DocStateMachine.checkTransition(p.getStatus(), DocStateMachine.APPROVED);
            p.setStatus(DocStateMachine.APPROVED);
            paymentMapper.updateById(p);
        }

        List<FinPaymentItemEntity> items = getPaymentItems(id);
        for (FinPaymentItemEntity item : items) {
            FinPayableEntity ap = payableMapper.selectById(item.getPayableId());
            if (ap == null) {
                throw new BizException(404, "应付单不存在: " + item.getPayableId());
            }
            int updated = payableMapper.applySettlement(ap.getId(), item.getAmount());
            if (updated == 0) {
                throw new BizException(409, "核销失败：应付单 " + ap.getDocNo()
                        + " 已关闭/已结清，或核销金额超出未清余额（并发冲突请重试）");
            }
            ap.setSettledAmount(ap.getSettledAmount().add(item.getAmount()));
            int cmp = ap.getSettledAmount().compareTo(ap.getAmount());
            ap.setStatus(cmp >= 0 ? "settled" : "partial");
        }
        DocStateMachine.checkTransition(p.getStatus(), DocStateMachine.POSTED);
        p.setStatus(DocStateMachine.POSTED);
        paymentMapper.updateById(p);
        eventPublisher.publish("finance", "payment", id, "posted",
                "付款单 " + p.getDocNo() + " 已过账，核销 " + items.size() + " 笔应付",
                Map.of("docNo", p.getDocNo(), "itemCount", items.size()));
    }
}
