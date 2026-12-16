package com.aierp.module.finance;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.exception.BizException;
import com.aierp.common.money.TaxSplit;
import com.aierp.module.base.entity.AccountEntity;
import com.aierp.module.base.entity.CustomerEntity;
import com.aierp.module.base.mapper.AccountMapper;
import com.aierp.module.base.mapper.CustomerMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.finance.dto.VoucherSaveReq;
import com.aierp.module.finance.entity.FinPayableEntity;
import com.aierp.module.finance.entity.FinReceivableEntity;
import com.aierp.module.finance.entity.FinVoucherEntity;
import com.aierp.module.finance.entity.FinVoucherEntryEntity;
import com.aierp.module.finance.mapper.FinPayableMapper;
import com.aierp.module.finance.mapper.FinReceivableMapper;
import com.aierp.module.finance.mapper.FinVoucherEntryMapper;
import com.aierp.module.finance.mapper.FinVoucherMapper;
import com.aierp.module.finance.service.GlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 总账：凭证校验/过账 + 试算平衡/利润表/账龄 + 价税分离。
 */
class GlServiceTest {

    private FinVoucherMapper voucherMapper;
    private FinVoucherEntryMapper entryMapper;
    private AccountMapper accountMapper;
    private FinReceivableMapper receivableMapper;
    private FinPayableMapper payableMapper;
    private CustomerMapper customerMapper;
    private SupplierMapper supplierMapper;
    private DocNoGenerator docNoGenerator;
    private GlService service;

    @BeforeEach
    void setUp() {
        voucherMapper = Mockito.mock(FinVoucherMapper.class);
        entryMapper = Mockito.mock(FinVoucherEntryMapper.class);
        accountMapper = Mockito.mock(AccountMapper.class);
        receivableMapper = Mockito.mock(FinReceivableMapper.class);
        payableMapper = Mockito.mock(FinPayableMapper.class);
        customerMapper = Mockito.mock(CustomerMapper.class);
        supplierMapper = Mockito.mock(SupplierMapper.class);
        docNoGenerator = Mockito.mock(DocNoGenerator.class);
        service = new GlService(voucherMapper, entryMapper, accountMapper, receivableMapper,
                payableMapper, customerMapper, supplierMapper, docNoGenerator);
    }

    private AccountEntity account(Long id, String code, String name, int direction, int type, int leaf) {
        AccountEntity a = new AccountEntity();
        a.setId(id);
        a.setCode(code);
        a.setName(name);
        a.setDirection(direction);
        a.setAccountType(type);
        a.setIsLeaf(leaf);
        a.setStatus(1);
        return a;
    }

    private VoucherSaveReq.Entry line(Long accountId, String debit, String credit) {
        VoucherSaveReq.Entry e = new VoucherSaveReq.Entry();
        e.setAccountId(accountId);
        e.setSummary("test");
        e.setDebit(debit == null ? null : new BigDecimal(debit));
        e.setCredit(credit == null ? null : new BigDecimal(credit));
        return e;
    }

    private VoucherSaveReq req(VoucherSaveReq.Entry... entries) {
        VoucherSaveReq r = new VoucherSaveReq();
        r.setVoucherDate(LocalDate.of(2026, 10, 5));
        r.setEntries(List.of(entries));
        return r;
    }

    private FinVoucherEntity voucher(Long id, LocalDate date, String status) {
        FinVoucherEntity v = new FinVoucherEntity();
        v.setId(id);
        v.setVoucherDate(date);
        v.setPeriod(date.getYear() + "-" + String.format("%02d", date.getMonthValue()));
        v.setStatus(status);
        v.setTotalDebit(new BigDecimal("500"));
        v.setTotalCredit(new BigDecimal("500"));
        return v;
    }

    private FinVoucherEntryEntity entry(Long voucherId, Long accountId, String debit, String credit) {
        FinVoucherEntryEntity e = new FinVoucherEntryEntity();
        e.setVoucherId(voucherId);
        e.setAccountId(accountId);
        e.setDebit(debit == null ? BigDecimal.ZERO : new BigDecimal(debit));
        e.setCredit(credit == null ? BigDecimal.ZERO : new BigDecimal(credit));
        return e;
    }

    @Test
    void createVoucherRejectsUnbalanced() {
        when(accountMapper.selectById(1L)).thenReturn(account(1L, "1001", "库存现金", 1, 1, 1));
        when(accountMapper.selectById(2L)).thenReturn(account(2L, "6001", "主营业务收入", 2, 4, 1));
        BizException e = assertThrows(BizException.class,
                () -> service.createVoucher(req(line(1L, "100", null), line(2L, null, "90"))));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("不平衡"));
    }

    @Test
    void createVoucherRejectsZeroAndBothSidesLine() {
        BizException zero = assertThrows(BizException.class,
                () -> service.createVoucher(req(line(1L, null, null))));
        assertEquals(400, zero.getCode());

        BizException both = assertThrows(BizException.class,
                () -> service.createVoucher(req(line(1L, "10", "10"))));
        assertEquals(400, both.getCode());
    }

    @Test
    void createVoucherRejectsMissingAndNonLeafAccount() {
        when(accountMapper.selectById(9L)).thenReturn(null);
        BizException missing = assertThrows(BizException.class,
                () -> service.createVoucher(req(line(9L, "10", null), line(1L, null, "10"))));
        assertEquals(404, missing.getCode());

        when(accountMapper.selectById(9L)).thenReturn(account(9L, "1001", "库存现金", 1, 1, 0));
        BizException nonLeaf = assertThrows(BizException.class,
                () -> service.createVoucher(req(line(9L, "10", null), line(1L, null, "10"))));
        assertEquals(400, nonLeaf.getCode());
    }

    @Test
    void createVoucherPersistsBalancedVoucher() {
        when(accountMapper.selectById(1L)).thenReturn(account(1L, "1001", "库存现金", 1, 1, 1));
        when(accountMapper.selectById(2L)).thenReturn(account(2L, "6001", "主营业务收入", 2, 4, 1));
        when(docNoGenerator.next("VO")).thenReturn("VO-TEST-1");
        when(voucherMapper.insert(any(FinVoucherEntity.class))).thenAnswer(inv -> {
            ((FinVoucherEntity) inv.getArgument(0)).setId(42L);
            return 1;
        });

        Long id = service.createVoucher(req(line(1L, "100", null), line(2L, null, "100")));
        assertEquals(Long.valueOf(42L), id);

        ArgumentCaptor<FinVoucherEntity> cap = ArgumentCaptor.forClass(FinVoucherEntity.class);
        verify(voucherMapper).insert(cap.capture());
        assertEquals("VO-TEST-1", cap.getValue().getDocNo());
        assertEquals("2026-10", cap.getValue().getPeriod());
        assertEquals(0, cap.getValue().getTotalDebit().compareTo(new BigDecimal("100")));
        assertEquals("draft", cap.getValue().getStatus());
        verify(entryMapper, Mockito.times(2)).insert(any(FinVoucherEntryEntity.class));
    }

    @Test
    void postAndDeleteOnlyForDraft() {
        FinVoucherEntity draft = voucher(1L, LocalDate.of(2026, 10, 5), "draft");
        when(voucherMapper.selectById(1L)).thenReturn(draft);
        service.postVoucher(1L);
        ArgumentCaptor<FinVoucherEntity> cap = ArgumentCaptor.forClass(FinVoucherEntity.class);
        verify(voucherMapper).updateById(cap.capture());
        assertEquals("posted", cap.getValue().getStatus());

        FinVoucherEntity posted = voucher(2L, LocalDate.of(2026, 10, 5), "posted");
        when(voucherMapper.selectById(2L)).thenReturn(posted);
        BizException e1 = assertThrows(BizException.class, () -> service.postVoucher(2L));
        assertEquals(400, e1.getCode());
        BizException e2 = assertThrows(BizException.class, () -> service.deleteVoucher(2L));
        assertEquals(400, e2.getCode());

        when(voucherMapper.selectById(3L)).thenReturn(null);
        BizException e3 = assertThrows(BizException.class, () -> service.postVoucher(3L));
        assertEquals(404, e3.getCode());
    }

    @Test
    void trialBalanceCombinesOpeningAndPeriod() {
        FinVoucherEntity sep = voucher(10L, LocalDate.of(2026, 9, 15), "posted");
        FinVoucherEntity oct = voucher(11L, LocalDate.of(2026, 10, 5), "posted");
        when(voucherMapper.selectList(any())).thenReturn(List.of(sep, oct));
        when(entryMapper.selectList(any())).thenReturn(List.of(
                entry(10L, 1L, "1000", null), entry(10L, 3L, null, "1000"),
                entry(11L, 1L, "500", null), entry(11L, 4L, null, "500")));
        when(accountMapper.selectList(any())).thenReturn(List.of(
                account(1L, "1001", "库存现金", 1, 1, 1),
                account(3L, "3001", "实收资本", 2, 3, 1),
                account(4L, "6001", "主营业务收入", 2, 4, 1)));

        Map<String, Object> tb = service.trialBalance("2026-10");
        assertEquals(new BigDecimal("500"), tb.get("totalDebit"));
        assertEquals(new BigDecimal("500"), tb.get("totalCredit"));
        assertEquals(Boolean.TRUE, tb.get("balanced"));

        List<Map<String, Object>> rows = (List<Map<String, Object>>) tb.get("rows");
        Map<String, Object> cash = rows.stream().filter(r -> "1001".equals(r.get("code"))).findFirst().orElseThrow();
        assertEquals(0, ((BigDecimal) cash.get("opening")).compareTo(new BigDecimal("1000")));
        assertEquals(0, ((BigDecimal) cash.get("debit")).compareTo(new BigDecimal("500")));
        assertEquals(0, ((BigDecimal) cash.get("closing")).compareTo(new BigDecimal("1500")));
        Map<String, Object> revenue = rows.stream().filter(r -> "6001".equals(r.get("code"))).findFirst().orElseThrow();
        assertEquals(0, ((BigDecimal) revenue.get("closing")).compareTo(new BigDecimal("500")));
    }

    @Test
    void incomeStatementAggregatesRevenueAndExpense() {
        FinVoucherEntity oct = voucher(20L, LocalDate.of(2026, 10, 6), "posted");
        when(voucherMapper.selectList(any())).thenReturn(List.of(oct));
        when(entryMapper.selectList(any())).thenReturn(List.of(
                entry(20L, 4L, "100", "800"),
                entry(20L, 5L, "300", null),
                entry(20L, 1L, null, "600")));
        when(accountMapper.selectBatchIds(anySet())).thenReturn(List.of(
                account(4L, "6001", "主营业务收入", 2, 4, 1),
                account(5L, "6602", "管理费用", 1, 4, 1),
                account(1L, "1001", "库存现金", 1, 1, 1)));

        Map<String, Object> r = service.incomeStatement("2026-10");
        assertEquals(0, ((BigDecimal) r.get("revenueTotal")).compareTo(new BigDecimal("700")));
        assertEquals(0, ((BigDecimal) r.get("expenseTotal")).compareTo(new BigDecimal("300")));
        assertEquals(0, ((BigDecimal) r.get("profit")).compareTo(new BigDecimal("400")));
    }

    @Test
    void balanceSheetBalancesWithProfitRow() {
        FinVoucherEntity oct = voucher(30L, LocalDate.of(2026, 10, 6), "posted");
        when(voucherMapper.selectList(any())).thenReturn(List.of(oct));
        when(entryMapper.selectList(any())).thenReturn(List.of(
                entry(30L, 1L, "2000", null),
                entry(30L, 6L, null, "1500"),
                entry(30L, 4L, null, "500")));
        when(accountMapper.selectBatchIds(anySet())).thenReturn(List.of(
                account(1L, "1002", "银行存款", 1, 1, 1),
                account(6L, "3001", "实收资本", 2, 3, 1),
                account(4L, "6001", "主营业务收入", 2, 4, 1)));

        Map<String, Object> bs = service.balanceSheet("2026-10");
        assertEquals(0, ((BigDecimal) bs.get("assetsTotal")).compareTo(new BigDecimal("2000")));
        assertEquals(0, ((BigDecimal) bs.get("equitiesTotal")).compareTo(new BigDecimal("1500")));
        assertEquals(0, ((BigDecimal) bs.get("profitTotal")).compareTo(new BigDecimal("500")));
        assertEquals(Boolean.TRUE, bs.get("balanced"));
    }

    @Test
    void agingBucketsOutstandingReceivables() {
        FinReceivableEntity r1 = new FinReceivableEntity();
        r1.setDocNo("AR-1");
        r1.setCustomerId(7L);
        r1.setAmount(new BigDecimal("1000"));
        r1.setSettledAmount(new BigDecimal("200"));
        r1.setDueDate(LocalDate.now().minusDays(40));
        r1.setStatus("partial");
        FinReceivableEntity r2 = new FinReceivableEntity();
        r2.setDocNo("AR-2");
        r2.setCustomerId(7L);
        r2.setAmount(new BigDecimal("500"));
        r2.setSettledAmount(BigDecimal.ZERO);
        r2.setDueDate(null);
        r2.setStatus("open");
        when(receivableMapper.selectList(any())).thenReturn(List.of(r1, r2));
        CustomerEntity customer = new CustomerEntity();
        customer.setId(7L);
        customer.setName("测试客户");
        when(customerMapper.selectBatchIds(anySet())).thenReturn(List.of(customer));

        Map<String, Object> aging = service.aging("receivable");
        assertEquals("receivable", aging.get("type"));
        assertEquals(0, ((BigDecimal) aging.get("total")).compareTo(new BigDecimal("1300")));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) aging.get("rows");
        Map<String, Object> row1 = rows.stream().filter(r -> "AR-1".equals(r.get("docNo"))).findFirst().orElseThrow();
        assertEquals("逾期31-60天", row1.get("bucket"));
        assertEquals(0, ((BigDecimal) row1.get("amount")).compareTo(new BigDecimal("800")));
        assertEquals("测试客户", row1.get("partner"));
        Map<String, Object> row2 = rows.stream().filter(r -> "AR-2".equals(r.get("docNo"))).findFirst().orElseThrow();
        assertEquals("未到期", row2.get("bucket"));
        Map<String, BigDecimal> totals = (Map<String, BigDecimal>) aging.get("bucketTotals");
        assertEquals(0, totals.get("逾期31-60天").compareTo(new BigDecimal("800")));
        assertEquals(0, totals.get("未到期").compareTo(new BigDecimal("500")));
    }

    @Test
    void agingPayableUsesSupplierNames() {
        FinPayableEntity p = new FinPayableEntity();
        p.setDocNo("AP-1");
        p.setSupplierId(8L);
        p.setAmount(new BigDecimal("300"));
        p.setSettledAmount(BigDecimal.ZERO);
        p.setDueDate(LocalDate.now().minusDays(5));
        p.setStatus("open");
        when(payableMapper.selectList(any())).thenReturn(List.of(p));
        when(customerMapper.selectBatchIds(anySet())).thenReturn(List.of());
        when(supplierMapper.selectBatchIds(anySet())).thenReturn(List.of());

        Map<String, Object> aging = service.aging("payable");
        assertEquals("payable", aging.get("type"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) aging.get("rows");
        assertEquals("逾期1-30天", rows.get(0).get("bucket"));
    }

    @Test
    void taxSplitComputesNetAndTax() {
        BigDecimal[] split = TaxSplit.split(new BigDecimal("113"), new BigDecimal("13"));
        assertEquals(0, split[0].compareTo(new BigDecimal("100.00")));
        assertEquals(0, split[1].compareTo(new BigDecimal("13.00")));

        BigDecimal[] zero = TaxSplit.split(new BigDecimal("100"), null);
        assertEquals(0, zero[0].compareTo(new BigDecimal("100.00")));
        assertEquals(0, zero[1].compareTo(BigDecimal.ZERO));

        BizException bad = assertThrows(BizException.class,
                () -> TaxSplit.split(new BigDecimal("100"), new BigDecimal("101")));
        assertEquals(400, bad.getCode());
    }
}
