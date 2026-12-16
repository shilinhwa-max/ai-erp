package com.aierp.module.finance.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.base.entity.AccountEntity;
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
import com.aierp.common.doc.DocNoGenerator;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 总账：凭证录入/过账 + 试算平衡 / 利润表 / 资产负债表 + 应收应付账龄。
 * 口径说明：报表基于已过账凭证实时汇总（无期末结转），资产负债表以「本年利润」行承载未结转损益。
 */
@Service
public class GlService {

    private static final DateTimeFormatter PERIOD = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final FinVoucherMapper voucherMapper;
    private final FinVoucherEntryMapper entryMapper;
    private final AccountMapper accountMapper;
    private final FinReceivableMapper receivableMapper;
    private final FinPayableMapper payableMapper;
    private final CustomerMapper customerMapper;
    private final SupplierMapper supplierMapper;
    private final DocNoGenerator docNoGenerator;

    public GlService(FinVoucherMapper voucherMapper, FinVoucherEntryMapper entryMapper,
                     AccountMapper accountMapper, FinReceivableMapper receivableMapper,
                     FinPayableMapper payableMapper, CustomerMapper customerMapper,
                     SupplierMapper supplierMapper, DocNoGenerator docNoGenerator) {
        this.voucherMapper = voucherMapper;
        this.entryMapper = entryMapper;
        this.accountMapper = accountMapper;
        this.receivableMapper = receivableMapper;
        this.payableMapper = payableMapper;
        this.customerMapper = customerMapper;
        this.supplierMapper = supplierMapper;
        this.docNoGenerator = docNoGenerator;
    }

    /* ---------- 凭证 ---------- */

    @Transactional
    public Long createVoucher(VoucherSaveReq req) {
        List<FinVoucherEntryEntity> entries = new ArrayList<>();
        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;
        int lineNo = 1;
        for (VoucherSaveReq.Entry e : req.getEntries()) {
            BigDecimal debit = nz(e.getDebit());
            BigDecimal credit = nz(e.getCredit());
            if (debit.signum() < 0 || credit.signum() < 0) {
                throw new BizException(400, "借贷金额不能为负");
            }
            if (debit.signum() == 0 && credit.signum() == 0) {
                throw new BizException(400, "第 " + lineNo + " 行借贷不能全为 0");
            }
            if (debit.signum() > 0 && credit.signum() > 0) {
                throw new BizException(400, "第 " + lineNo + " 行不能同时填写借贷");
            }
            AccountEntity account = accountMapper.selectById(e.getAccountId());
            if (account == null) {
                throw new BizException(404, "科目不存在：" + e.getAccountId());
            }
            if (account.getIsLeaf() != null && account.getIsLeaf() == 0) {
                throw new BizException(400, "请选择明细科目");
            }
            FinVoucherEntryEntity row = new FinVoucherEntryEntity();
            row.setLineNo(lineNo++);
            row.setAccountId(e.getAccountId());
            row.setSummary(e.getSummary());
            row.setDebit(debit);
            row.setCredit(credit);
            entries.add(row);
            totalDebit = totalDebit.add(debit);
            totalCredit = totalCredit.add(credit);
        }
        if (totalDebit.signum() == 0 && totalCredit.signum() == 0) {
            throw new BizException(400, "凭证金额不能为 0");
        }
        if (totalDebit.compareTo(totalCredit) != 0) {
            throw new BizException(400, "借贷不平衡：借 " + totalDebit + " / 贷 " + totalCredit);
        }

        FinVoucherEntity voucher = new FinVoucherEntity();
        voucher.setDocNo(docNoGenerator.next("VO"));
        voucher.setVoucherDate(req.getVoucherDate());
        voucher.setPeriod(req.getVoucherDate().format(PERIOD));
        voucher.setStatus("draft");
        voucher.setSourceType("manual");
        voucher.setRemark(req.getRemark());
        voucher.setTotalDebit(totalDebit);
        voucher.setTotalCredit(totalCredit);
        voucherMapper.insert(voucher);
        for (FinVoucherEntryEntity row : entries) {
            row.setVoucherId(voucher.getId());
            entryMapper.insert(row);
        }
        return voucher.getId();
    }

    @Transactional
    public void postVoucher(Long id) {
        FinVoucherEntity voucher = requireVoucher(id);
        if (!"draft".equals(voucher.getStatus())) {
            throw new BizException(400, "仅草稿凭证可过账");
        }
        voucher.setStatus("posted");
        voucherMapper.updateById(voucher);
    }

    @Transactional
    public void deleteVoucher(Long id) {
        FinVoucherEntity voucher = requireVoucher(id);
        if (!"draft".equals(voucher.getStatus())) {
            throw new BizException(400, "仅草稿凭证可删除");
        }
        voucherMapper.deleteById(id);
        entryMapper.delete(new LambdaQueryWrapper<FinVoucherEntryEntity>()
                .eq(FinVoucherEntryEntity::getVoucherId, id));
    }

    public Page<FinVoucherEntity> pageVouchers(long page, long size, String period) {
        LambdaQueryWrapper<FinVoucherEntity> query = new LambdaQueryWrapper<FinVoucherEntity>()
                .eq(period != null && !period.isBlank(), FinVoucherEntity::getPeriod, period)
                .orderByDesc(FinVoucherEntity::getId);
        return voucherMapper.selectPage(new Page<>(page, size), query);
    }

    public Map<String, Object> voucherDetail(Long id) {
        FinVoucherEntity voucher = requireVoucher(id);
        List<FinVoucherEntryEntity> entries = entryMapper.selectList(
                new LambdaQueryWrapper<FinVoucherEntryEntity>()
                        .eq(FinVoucherEntryEntity::getVoucherId, id)
                        .orderByAsc(FinVoucherEntryEntity::getLineNo));
        Map<Long, AccountEntity> accounts = accountsOf(entries.stream()
                .map(FinVoucherEntryEntity::getAccountId).collect(Collectors.toSet()));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (FinVoucherEntryEntity entry : entries) {
            AccountEntity account = accounts.get(entry.getAccountId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("lineNo", entry.getLineNo());
            row.put("accountId", entry.getAccountId());
            row.put("accountCode", account == null ? "" : account.getCode());
            row.put("accountName", account == null ? "" : account.getName());
            row.put("summary", entry.getSummary());
            row.put("debit", entry.getDebit());
            row.put("credit", entry.getCredit());
            rows.add(row);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("voucher", voucher);
        result.put("entries", rows);
        return result;
    }

    /* ---------- 报表 ---------- */

    public Map<String, Object> trialBalance(String period) {
        PeriodRange range = periodRange(period);
        List<DatedEntry> all = loadPostedEntries(null, range.end().minusDays(1));
        Map<Long, BigDecimal[]> agg = new HashMap<>();
        for (DatedEntry de : all) {
            BigDecimal[] a = agg.computeIfAbsent(de.entry().getAccountId(), k -> new BigDecimal[]{ZERO, ZERO, ZERO});
            BigDecimal debit = nz(de.entry().getDebit());
            BigDecimal credit = nz(de.entry().getCredit());
            if (de.date().isBefore(range.start())) {
                a[0] = a[0].add(debit).subtract(credit);
            } else {
                a[1] = a[1].add(debit);
                a[2] = a[2].add(credit);
            }
        }
        List<AccountEntity> accounts = activeAccounts();
        List<Map<String, Object>> rows = new ArrayList<>();
        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;
        for (AccountEntity account : accounts) {
            BigDecimal[] a = agg.get(account.getId());
            if (a == null) {
                continue;
            }
            BigDecimal opening = signed(a[0], account.getDirection());
            BigDecimal closing = signed(a[0].add(a[1]).subtract(a[2]), account.getDirection());
            totalDebit = totalDebit.add(a[1]);
            totalCredit = totalCredit.add(a[2]);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("accountId", account.getId());
            row.put("code", account.getCode());
            row.put("name", account.getName());
            row.put("direction", account.getDirection());
            row.put("opening", opening);
            row.put("debit", a[1]);
            row.put("credit", a[2]);
            row.put("closing", closing);
            rows.add(row);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", range.period());
        result.put("rows", rows);
        result.put("totalDebit", totalDebit);
        result.put("totalCredit", totalCredit);
        result.put("balanced", totalDebit.compareTo(totalCredit) == 0);
        return result;
    }

    public Map<String, Object> incomeStatement(String period) {
        PeriodRange range = periodRange(period);
        List<DatedEntry> entries = loadPostedEntries(range.start(), range.end().minusDays(1));
        Map<Long, BigDecimal> netByAccount = new HashMap<>();
        for (DatedEntry de : entries) {
            netByAccount.merge(de.entry().getAccountId(),
                    nz(de.entry().getDebit()).subtract(nz(de.entry().getCredit())), BigDecimal::add);
        }
        Map<Long, AccountEntity> accounts = accountsOf(netByAccount.keySet());
        List<Map<String, Object>> revenue = new ArrayList<>();
        List<Map<String, Object>> expense = new ArrayList<>();
        BigDecimal revenueTotal = ZERO;
        BigDecimal expenseTotal = ZERO;
        for (Map.Entry<Long, BigDecimal> e : netByAccount.entrySet()) {
            AccountEntity account = accounts.get(e.getKey());
            if (account == null || account.getAccountType() == null || account.getAccountType() != 4) {
                continue;
            }
            BigDecimal amount = account.getDirection() != null && account.getDirection() == 2
                    ? e.getValue().negate() : e.getValue();
            if (amount.signum() == 0) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", account.getCode());
            row.put("name", account.getName());
            row.put("amount", amount);
            if (account.getDirection() != null && account.getDirection() == 2) {
                revenue.add(row);
                revenueTotal = revenueTotal.add(amount);
            } else {
                expense.add(row);
                expenseTotal = expenseTotal.add(amount);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", range.period());
        result.put("revenue", revenue);
        result.put("expense", expense);
        result.put("revenueTotal", revenueTotal);
        result.put("expenseTotal", expenseTotal);
        result.put("profit", revenueTotal.subtract(expenseTotal));
        return result;
    }

    public Map<String, Object> balanceSheet(String period) {
        PeriodRange range = periodRange(period);
        List<DatedEntry> all = loadPostedEntries(null, range.end().minusDays(1));
        Map<Long, BigDecimal> netByAccount = new HashMap<>();
        for (DatedEntry de : all) {
            netByAccount.merge(de.entry().getAccountId(),
                    nz(de.entry().getDebit()).subtract(nz(de.entry().getCredit())), BigDecimal::add);
        }
        Map<Long, AccountEntity> accounts = accountsOf(netByAccount.keySet());
        List<Map<String, Object>> assets = new ArrayList<>();
        List<Map<String, Object>> liabilities = new ArrayList<>();
        List<Map<String, Object>> equities = new ArrayList<>();
        BigDecimal assetsTotal = ZERO;
        BigDecimal liabilitiesTotal = ZERO;
        BigDecimal equitiesTotal = ZERO;
        BigDecimal profitTotal = ZERO;
        for (Map.Entry<Long, BigDecimal> e : netByAccount.entrySet()) {
            AccountEntity account = accounts.get(e.getKey());
            if (account == null || account.getAccountType() == null) {
                continue;
            }
            BigDecimal closing = signed(e.getValue(), account.getDirection());
            if (closing.signum() == 0) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", account.getCode());
            row.put("name", account.getName());
            row.put("amount", closing);
            switch (account.getAccountType()) {
                case 1 -> { assets.add(row); assetsTotal = assetsTotal.add(closing); }
                case 2 -> { liabilities.add(row); liabilitiesTotal = liabilitiesTotal.add(closing); }
                case 3 -> { equities.add(row); equitiesTotal = equitiesTotal.add(closing); }
                case 4 -> profitTotal = profitTotal.add(closing);
                default -> { }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("period", range.period());
        result.put("assets", assets);
        result.put("liabilities", liabilities);
        result.put("equities", equities);
        result.put("assetsTotal", assetsTotal);
        result.put("liabilitiesTotal", liabilitiesTotal);
        result.put("equitiesTotal", equitiesTotal);
        result.put("profitTotal", profitTotal);
        result.put("balanced", assetsTotal.compareTo(liabilitiesTotal.add(equitiesTotal).add(profitTotal)) == 0);
        return result;
    }

    public Map<String, Object> aging(String type) {
        boolean receivable = !"payable".equalsIgnoreCase(type);
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, BigDecimal> bucketTotals = new LinkedHashMap<>();
        BigDecimal grandTotal = ZERO;

        if (receivable) {
            List<FinReceivableEntity> list = receivableMapper.selectList(
                    new LambdaQueryWrapper<FinReceivableEntity>().in(FinReceivableEntity::getStatus, "open", "partial"));
            Map<Long, String> names = namesOf(list.stream().map(FinReceivableEntity::getCustomerId).collect(Collectors.toSet()), true);
            for (FinReceivableEntity r : list) {
                BigDecimal outstanding = nz(r.getAmount()).subtract(nz(r.getSettledAmount()));
                if (outstanding.signum() <= 0) {
                    continue;
                }
                rows.add(agingRow(r.getDocNo(), names.get(r.getCustomerId()), outstanding, r.getDueDate(), today));
            }
        } else {
            List<FinPayableEntity> list = payableMapper.selectList(
                    new LambdaQueryWrapper<FinPayableEntity>().in(FinPayableEntity::getStatus, "open", "partial"));
            Map<Long, String> names = namesOf(list.stream().map(FinPayableEntity::getSupplierId).collect(Collectors.toSet()), false);
            for (FinPayableEntity p : list) {
                BigDecimal outstanding = nz(p.getAmount()).subtract(nz(p.getSettledAmount()));
                if (outstanding.signum() <= 0) {
                    continue;
                }
                rows.add(agingRow(p.getDocNo(), names.get(p.getSupplierId()), outstanding, p.getDueDate(), today));
            }
        }
        grandTotal = rows.stream().map(r -> (BigDecimal) r.get("amount")).reduce(ZERO, BigDecimal::add);
        for (Map<String, Object> row : rows) {
            bucketTotals.merge((String) row.get("bucket"), (BigDecimal) row.get("amount"), BigDecimal::add);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", receivable ? "receivable" : "payable");
        result.put("asOf", today);
        result.put("rows", rows);
        result.put("bucketTotals", bucketTotals);
        result.put("total", grandTotal);
        return result;
    }

    /* ---------- 内部 ---------- */

    private Map<String, Object> agingRow(String docNo, String partner, BigDecimal amount,
                                         LocalDate dueDate, LocalDate today) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("docNo", docNo);
        row.put("partner", partner == null ? "" : partner);
        row.put("amount", amount);
        row.put("dueDate", dueDate);
        long overdueDays = 0;
        String bucket;
        if (dueDate == null || !dueDate.isBefore(today)) {
            bucket = "未到期";
        } else {
            overdueDays = ChronoUnit.DAYS.between(dueDate, today);
            if (overdueDays <= 30) {
                bucket = "逾期1-30天";
            } else if (overdueDays <= 60) {
                bucket = "逾期31-60天";
            } else if (overdueDays <= 90) {
                bucket = "逾期61-90天";
            } else {
                bucket = "逾期90天以上";
            }
        }
        row.put("overdueDays", overdueDays);
        row.put("bucket", bucket);
        return row;
    }

    private Map<Long, String> namesOf(Set<Long> ids, boolean customer) {
        Map<Long, String> names = new HashMap<>();
        if (ids.isEmpty()) {
            return names;
        }
        if (customer) {
            customerMapper.selectBatchIds(ids).forEach(c -> names.put(c.getId(), c.getName()));
        } else {
            supplierMapper.selectBatchIds(ids).forEach(s -> names.put(s.getId(), s.getName()));
        }
        return names;
    }

    private FinVoucherEntity requireVoucher(Long id) {
        FinVoucherEntity voucher = voucherMapper.selectById(id);
        if (voucher == null) {
            throw new BizException(404, "凭证不存在");
        }
        return voucher;
    }

    private List<AccountEntity> activeAccounts() {
        return accountMapper.selectList(new LambdaQueryWrapper<AccountEntity>()
                .eq(AccountEntity::getStatus, 1)
                .orderByAsc(AccountEntity::getCode));
    }

    private Map<Long, AccountEntity> accountsOf(Set<Long> ids) {
        Map<Long, AccountEntity> map = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return map;
        }
        accountMapper.selectBatchIds(ids).forEach(a -> map.put(a.getId(), a));
        return map;
    }

    private record PeriodRange(String period, LocalDate start, LocalDate end) {
    }

    private PeriodRange periodRange(String period) {
        String p = (period == null || period.isBlank()) ? LocalDate.now().format(PERIOD) : period;
        YearMonth ym;
        try {
            ym = YearMonth.parse(p, PERIOD);
        } catch (Exception e) {
            throw new BizException(400, "期间格式应为 YYYY-MM");
        }
        return new PeriodRange(p, ym.atDay(1), ym.plusMonths(1).atDay(1));
    }

    private record DatedEntry(FinVoucherEntryEntity entry, LocalDate date) {
    }

    private List<DatedEntry> loadPostedEntries(LocalDate from, LocalDate to) {
        LambdaQueryWrapper<FinVoucherEntity> query = new LambdaQueryWrapper<FinVoucherEntity>()
                .eq(FinVoucherEntity::getStatus, "posted")
                .ge(from != null, FinVoucherEntity::getVoucherDate, from)
                .le(FinVoucherEntity::getVoucherDate, to);
        List<FinVoucherEntity> vouchers = voucherMapper.selectList(query);
        if (vouchers.isEmpty()) {
            return List.of();
        }
        Map<Long, LocalDate> dates = vouchers.stream()
                .collect(Collectors.toMap(FinVoucherEntity::getId, FinVoucherEntity::getVoucherDate));
        List<FinVoucherEntryEntity> entries = entryMapper.selectList(
                new LambdaQueryWrapper<FinVoucherEntryEntity>()
                        .in(FinVoucherEntryEntity::getVoucherId, dates.keySet()));
        return entries.stream()
                .map(e -> new DatedEntry(e, dates.get(e.getVoucherId())))
                .collect(Collectors.toList());
    }

    private static BigDecimal signed(BigDecimal netDebit, Integer direction) {
        return direction != null && direction == 2 ? netDebit.negate() : netDebit;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
