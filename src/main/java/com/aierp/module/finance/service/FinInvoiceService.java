package com.aierp.module.finance.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.doc.DocNoGenerator;
import com.aierp.module.base.mapper.CustomerMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.finance.dto.InvoiceSaveReq;
import com.aierp.module.finance.entity.FinInvoiceEntity;
import com.aierp.module.finance.mapper.FinInvoiceMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 发票台账：采购/销售发票登记（不含税 + 税率 → 税额/价税合计）。
 */
@Service
public class FinInvoiceService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final FinInvoiceMapper invoiceMapper;
    private final CustomerMapper customerMapper;
    private final SupplierMapper supplierMapper;
    private final DocNoGenerator docNoGenerator;

    public FinInvoiceService(FinInvoiceMapper invoiceMapper, CustomerMapper customerMapper,
                             SupplierMapper supplierMapper, DocNoGenerator docNoGenerator) {
        this.invoiceMapper = invoiceMapper;
        this.customerMapper = customerMapper;
        this.supplierMapper = supplierMapper;
        this.docNoGenerator = docNoGenerator;
    }

    @Transactional
    public Long create(InvoiceSaveReq req) {
        String type = req.getInvoiceType();
        if (!"purchase".equals(type) && !"sales".equals(type)) {
            throw new BizException(400, "发票类型仅支持 purchase / sales");
        }
        if ("sales".equals(type)) {
            if (customerMapper.selectById(req.getPartnerId()) == null) {
                throw new BizException(404, "客户不存在");
            }
        } else if (supplierMapper.selectById(req.getPartnerId()) == null) {
            throw new BizException(404, "供应商不存在");
        }
        BigDecimal rate = req.getTaxRate() == null ? BigDecimal.ZERO : req.getTaxRate();
        if (rate.signum() < 0 || rate.compareTo(HUNDRED) > 0) {
            throw new BizException(400, "税率需在 0-100 之间");
        }
        BigDecimal net = req.getNetAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal tax = net.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);

        FinInvoiceEntity invoice = new FinInvoiceEntity();
        invoice.setDocNo(docNoGenerator.next("IV"));
        invoice.setInvoiceType(type);
        invoice.setInvoiceNo(req.getInvoiceNo());
        invoice.setInvoiceDate(req.getInvoiceDate());
        invoice.setPartnerId(req.getPartnerId());
        invoice.setNetAmount(net);
        invoice.setTaxRate(rate);
        invoice.setTaxAmount(tax);
        invoice.setTotalAmount(net.add(tax));
        invoice.setSourceType("manual");
        invoice.setStatus("draft");
        invoice.setRemark(req.getRemark());
        invoiceMapper.insert(invoice);
        return invoice.getId();
    }

    @Transactional
    public void register(Long id) {
        FinInvoiceEntity invoice = require(id);
        if (!"draft".equals(invoice.getStatus())) {
            throw new BizException(400, "仅草稿发票可登记");
        }
        invoice.setStatus("registered");
        invoiceMapper.updateById(invoice);
    }

    @Transactional
    public void delete(Long id) {
        FinInvoiceEntity invoice = require(id);
        if (!"draft".equals(invoice.getStatus())) {
            throw new BizException(400, "仅草稿发票可删除");
        }
        invoiceMapper.deleteById(id);
    }

    public Page<FinInvoiceEntity> page(long page, long size, String type) {
        LambdaQueryWrapper<FinInvoiceEntity> query = new LambdaQueryWrapper<FinInvoiceEntity>()
                .eq(type != null && !type.isBlank(), FinInvoiceEntity::getInvoiceType, type)
                .orderByDesc(FinInvoiceEntity::getId);
        return invoiceMapper.selectPage(new Page<>(page, size), query);
    }

    private FinInvoiceEntity require(Long id) {
        FinInvoiceEntity invoice = invoiceMapper.selectById(id);
        if (invoice == null) {
            throw new BizException(404, "发票不存在");
        }
        return invoice;
    }
}
