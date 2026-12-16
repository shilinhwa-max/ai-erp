package com.aierp.module.finance.service;

import com.aierp.common.exception.BizException;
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
import com.aierp.module.base.mapper.CustomerMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * 财务核销：部分核销 / 全额核销 / 超额核销拦截（R-07 / 流程文件 §4 步骤 1.4）
 */
@ExtendWith(MockitoExtension.class)
class FinanceServiceTest {

    @Mock private FinReceivableMapper receivableMapper;
    @Mock private FinReceiptMapper receiptMapper;
    @Mock private FinReceiptItemMapper receiptItemMapper;
    @Mock private FinPayableMapper payableMapper;
    @Mock private FinPaymentMapper paymentMapper;
    @Mock private FinPaymentItemMapper paymentItemMapper;
    @Mock private CustomerMapper customerMapper;
    @Mock private SupplierMapper supplierMapper;
    @Mock private DocNoGenerator docNoGenerator;
    @Mock private EventPublisher eventPublisher;

    private FinanceService service;

    private static final Long CUST = 1L;
    private static final Long SUPP = 1L;
    private static final Long USER = 1L;

    @BeforeEach
    void setUp() {
        service = new FinanceService(receivableMapper, receiptMapper, receiptItemMapper,
                payableMapper, paymentMapper, paymentItemMapper,
                customerMapper, supplierMapper, docNoGenerator, eventPublisher);
        org.mockito.Mockito.lenient().when(docNoGenerator.next(any())).thenReturn("TEST-0001");
    }

    private static BigDecimal bd(String s) {
        return new BigDecimal(s);
    }

    private FinReceivableEntity ar(String amount, String settled, String status) {
        FinReceivableEntity a = new FinReceivableEntity();
        a.setId(1L);
        a.setDocNo("AR-001");
        a.setCustomerId(CUST);
        a.setAmount(bd(amount));
        a.setSettledAmount(bd(settled));
        a.setStatus(status);
        return a;
    }

    private FinPayableEntity ap(String amount, String settled, String status) {
        FinPayableEntity a = new FinPayableEntity();
        a.setId(1L);
        a.setDocNo("AP-001");
        a.setSupplierId(SUPP);
        a.setAmount(bd(amount));
        a.setSettledAmount(bd(settled));
        a.setStatus(status);
        return a;
    }

    private FinReceiptEntity receipt(String status) {
        FinReceiptEntity r = new FinReceiptEntity();
        r.setId(10L);
        r.setDocNo("RC-001");
        r.setCustomerId(CUST);
        r.setStatus(status);
        return r;
    }

    private FinReceiptItemEntity receiptItem(Long arId, String amount) {
        FinReceiptItemEntity i = new FinReceiptItemEntity();
        i.setReceiptId(10L);
        i.setReceivableId(arId);
        i.setAmount(bd(amount));
        return i;
    }

    // ================= 应收核销 =================

    @Test
    @DisplayName("部分核销：800 收 500 → settled=500, status=partial")
    void partialSettlement() {
        FinReceivableEntity ar = ar("800", "0", "open");
        when(receiptMapper.selectById(10L)).thenReturn(receipt("approved"));
        when(receiptItemMapper.selectList(any())).thenReturn(List.of(receiptItem(1L, "500")));
        when(receivableMapper.selectById(1L)).thenReturn(ar);
        when(receivableMapper.applySettlement(anyLong(), any(BigDecimal.class))).thenReturn(1);

        service.postReceipt(10L, USER);

        assertEquals(0, bd("500").compareTo(ar.getSettledAmount()));
        assertEquals("partial", ar.getStatus());
    }

    @Test
    @DisplayName("全额核销：800 收 800 → settled=800, status=settled")
    void fullSettlement() {
        FinReceivableEntity ar = ar("800", "0", "open");
        when(receiptMapper.selectById(10L)).thenReturn(receipt("approved"));
        when(receiptItemMapper.selectList(any())).thenReturn(List.of(receiptItem(1L, "800")));
        when(receivableMapper.selectById(1L)).thenReturn(ar);
        when(receivableMapper.applySettlement(anyLong(), any(BigDecimal.class))).thenReturn(1);

        service.postReceipt(10L, USER);

        assertEquals(0, bd("800").compareTo(ar.getSettledAmount()));
        assertEquals("settled", ar.getStatus());
    }

    @Test
    @DisplayName("累计多次核销：300 + 500 → settled=800, status=settled")
    void cumulativeSettlement() {
        FinReceivableEntity ar = ar("800", "300", "partial");
        when(receiptMapper.selectById(10L)).thenReturn(receipt("approved"));
        when(receiptItemMapper.selectList(any())).thenReturn(List.of(receiptItem(1L, "500")));
        when(receivableMapper.selectById(1L)).thenReturn(ar);
        when(receivableMapper.applySettlement(anyLong(), any(BigDecimal.class))).thenReturn(1);

        service.postReceipt(10L, USER);

        assertEquals(0, bd("800").compareTo(ar.getSettledAmount()));
        assertEquals("settled", ar.getStatus());
    }

    @Test
    @DisplayName("draft 单据过账：内部完成 draft→approved→posted")
    void postFromDraftWalksThroughApproved() {
        FinReceivableEntity ar = ar("100", "0", "open");
        FinReceiptEntity r = receipt("draft");
        when(receiptMapper.selectById(10L)).thenReturn(r);
        when(receiptMapper.updateById(any(FinReceiptEntity.class))).thenReturn(1);
        when(receiptItemMapper.selectList(any())).thenReturn(List.of(receiptItem(1L, "100")));
        when(receivableMapper.selectById(1L)).thenReturn(ar);
        when(receivableMapper.applySettlement(anyLong(), any(BigDecimal.class))).thenReturn(1);

        service.postReceipt(10L, USER);

        assertEquals("posted", r.getStatus(), "draft 直接过账后应为 posted");
        assertEquals("settled", ar.getStatus());
    }

    @Test
    @DisplayName("已 posted 的收款单不可重复过账")
    void cannotPostTwice() {
        when(receiptMapper.selectById(10L)).thenReturn(receipt("posted"));
        BizException e = assertThrows(BizException.class, () -> service.postReceipt(10L, USER));
        assertEquals(409, e.getCode());
    }

    @Test
    @DisplayName("创建时超额核销必须被拒绝")
    void overSettlementRejectedAtCreate() {
        when(receiptMapper.insert(any(FinReceiptEntity.class))).thenAnswer(inv -> {
            ((FinReceiptEntity) inv.getArgument(0)).setId(10L);
            return 1;
        });
        when(receivableMapper.selectById(1L)).thenReturn(ar("800", "0", "open"));

        FinReceiptSaveReq req = new FinReceiptSaveReq();
        req.setCustomerId(CUST);
        req.setAmount(bd("900"));
        FinReceiptSaveReq.Item item = new FinReceiptSaveReq.Item();
        item.setReceivableId(1L);
        item.setAmount(bd("900"));
        req.setItems(List.of(item));

        BizException e = assertThrows(BizException.class, () -> service.createReceipt(req));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("未清"));
    }

    @Test
    @DisplayName("原子核销返回 0（并发冲突/超额）→ 409 且不累加（B06/R-03）")
    void settlementConflictRejected() {
        FinReceivableEntity ar = ar("800", "700", "partial");
        when(receiptMapper.selectById(10L)).thenReturn(receipt("approved"));
        when(receiptItemMapper.selectList(any())).thenReturn(List.of(receiptItem(1L, "100")));
        when(receivableMapper.selectById(1L)).thenReturn(ar);
        when(receivableMapper.applySettlement(anyLong(), any(BigDecimal.class))).thenReturn(0);

        BizException e = assertThrows(BizException.class, () -> service.postReceipt(10L, USER));
        assertEquals(409, e.getCode());
        assertEquals(0, bd("700").compareTo(ar.getSettledAmount()), "冲突时不得在内存中累加");
        assertEquals("partial", ar.getStatus());
    }

    @Test
    @DisplayName("跨客户核销必须被拒绝")
    void crossCustomerRejected() {
        when(receiptMapper.insert(any(FinReceiptEntity.class))).thenAnswer(inv -> {
            ((FinReceiptEntity) inv.getArgument(0)).setId(10L);
            return 1;
        });
        FinReceivableEntity other = ar("800", "0", "open");
        other.setCustomerId(999L);
        when(receivableMapper.selectById(1L)).thenReturn(other);

        FinReceiptSaveReq req = new FinReceiptSaveReq();
        req.setCustomerId(CUST);
        req.setAmount(bd("100"));
        FinReceiptSaveReq.Item item = new FinReceiptSaveReq.Item();
        item.setReceivableId(1L);
        item.setAmount(bd("100"));
        req.setItems(List.of(item));

        BizException e = assertThrows(BizException.class, () -> service.createReceipt(req));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("客户不一致"));
    }

    @Test
    @DisplayName("不存在的应收单返回 404")
    void missingReceivableRejected() {
        when(receiptMapper.insert(any(FinReceiptEntity.class))).thenAnswer(inv -> {
            ((FinReceiptEntity) inv.getArgument(0)).setId(10L);
            return 1;
        });
        when(receivableMapper.selectById(1L)).thenReturn(null);

        FinReceiptSaveReq req = new FinReceiptSaveReq();
        req.setCustomerId(CUST);
        req.setAmount(bd("100"));
        FinReceiptSaveReq.Item item = new FinReceiptSaveReq.Item();
        item.setReceivableId(1L);
        item.setAmount(bd("100"));
        req.setItems(List.of(item));

        assertEquals(404, assertThrows(BizException.class, () -> service.createReceipt(req)).getCode());
    }

    // ================= 应付核销（对称验证） =================

    @Test
    @DisplayName("付款核销 → partial；同单重复过账拒绝；第二笔付款后 → settled")
    void paymentSettlement() {
        FinPayableEntity ap = ap("5000", "0", "open");
        FinPaymentEntity p = new FinPaymentEntity();
        p.setId(20L);
        p.setDocNo("PY-001");
        p.setSupplierId(SUPP);
        p.setStatus("approved");

        FinPaymentItemEntity item = new FinPaymentItemEntity();
        item.setPaymentId(20L);
        item.setPayableId(1L);
        item.setAmount(bd("2000"));

        when(paymentMapper.selectById(20L)).thenReturn(p);
        when(paymentMapper.updateById(any(FinPaymentEntity.class))).thenReturn(1);
        when(paymentItemMapper.selectList(any())).thenReturn(List.of(item));
        when(payableMapper.selectById(1L)).thenReturn(ap);
        when(payableMapper.applySettlement(anyLong(), any(BigDecimal.class))).thenReturn(1);

        service.postPayment(20L, USER);
        assertEquals("partial", ap.getStatus());
        assertEquals(0, bd("2000").compareTo(ap.getSettledAmount()));

        BizException e = assertThrows(BizException.class, () -> service.postPayment(20L, USER));
        assertEquals(409, e.getCode(), "已过账的付款单不得重复过账");
        assertEquals(0, bd("2000").compareTo(ap.getSettledAmount()), "重复过账不得再次累加核销");

        FinPaymentEntity p2 = new FinPaymentEntity();
        p2.setId(21L);
        p2.setDocNo("PY-002");
        p2.setSupplierId(SUPP);
        p2.setStatus("approved");
        FinPaymentItemEntity item2 = new FinPaymentItemEntity();
        item2.setPaymentId(21L);
        item2.setPayableId(1L);
        item2.setAmount(bd("3000"));
        when(paymentMapper.selectById(21L)).thenReturn(p2);
        when(paymentItemMapper.selectList(any())).thenReturn(List.of(item2));

        service.postPayment(21L, USER);
        assertEquals("settled", ap.getStatus());
        assertEquals(0, bd("5000").compareTo(ap.getSettledAmount()));
    }

    @Test
    @DisplayName("付款单不存在返回 404")
    void missingPaymentRejected() {
        when(paymentMapper.selectById(20L)).thenReturn(null);
        assertEquals(404, assertThrows(BizException.class, () -> service.postPayment(20L, USER)).getCode());
    }

    @Test
    @DisplayName("过账后应落审计事件")
    void settlementPublishesEvent() {
        FinReceivableEntity ar = ar("100", "0", "open");
        when(receiptMapper.selectById(10L)).thenReturn(receipt("approved"));
        when(receiptMapper.updateById(any(FinReceiptEntity.class))).thenReturn(1);
        when(receiptItemMapper.selectList(any())).thenReturn(List.of(receiptItem(1L, "100")));
        when(receivableMapper.selectById(1L)).thenReturn(ar);
        when(receivableMapper.applySettlement(anyLong(), any(BigDecimal.class))).thenReturn(1);

        service.postReceipt(10L, USER);

        org.mockito.Mockito.verify(eventPublisher, org.mockito.Mockito.atLeastOnce())
                .publish(eqModule("finance"), any(), any(), any(), any(), any());
    }

    private static String eqModule(String m) {
        return org.mockito.ArgumentMatchers.eq(m);
    }
}