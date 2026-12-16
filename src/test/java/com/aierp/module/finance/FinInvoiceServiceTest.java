package com.aierp.module.finance;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.exception.BizException;
import com.aierp.module.base.entity.CustomerEntity;
import com.aierp.module.base.entity.SupplierEntity;
import com.aierp.module.base.mapper.CustomerMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.finance.dto.InvoiceSaveReq;
import com.aierp.module.finance.entity.FinInvoiceEntity;
import com.aierp.module.finance.mapper.FinInvoiceMapper;
import com.aierp.module.finance.service.FinInvoiceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 发票台账：类型/往来校验 + 税额计算 + 登记与删除规则。
 */
class FinInvoiceServiceTest {

    private FinInvoiceMapper invoiceMapper;
    private CustomerMapper customerMapper;
    private SupplierMapper supplierMapper;
    private DocNoGenerator docNoGenerator;
    private FinInvoiceService service;

    @BeforeEach
    void setUp() {
        invoiceMapper = Mockito.mock(FinInvoiceMapper.class);
        customerMapper = Mockito.mock(CustomerMapper.class);
        supplierMapper = Mockito.mock(SupplierMapper.class);
        docNoGenerator = Mockito.mock(DocNoGenerator.class);
        service = new FinInvoiceService(invoiceMapper, customerMapper, supplierMapper, docNoGenerator);
    }

    private InvoiceSaveReq req(String type, String net, String rate) {
        InvoiceSaveReq r = new InvoiceSaveReq();
        r.setInvoiceType(type);
        r.setInvoiceNo("INV-001");
        r.setInvoiceDate(LocalDate.of(2026, 10, 5));
        r.setPartnerId(7L);
        r.setNetAmount(new BigDecimal(net));
        r.setTaxRate(rate == null ? null : new BigDecimal(rate));
        return r;
    }

    private FinInvoiceEntity invoice(Long id, String status) {
        FinInvoiceEntity inv = new FinInvoiceEntity();
        inv.setId(id);
        inv.setStatus(status);
        inv.setDocNo("IV-1");
        return inv;
    }

    @Test
    void createSalesInvoiceComputesTaxAndTotal() {
        CustomerEntity customer = new CustomerEntity();
        customer.setId(7L);
        customer.setName("测试客户");
        when(customerMapper.selectById(7L)).thenReturn(customer);
        when(docNoGenerator.next("IV")).thenReturn("IV-TEST-1");
        when(invoiceMapper.insert(any(FinInvoiceEntity.class))).thenAnswer(inv -> {
            ((FinInvoiceEntity) inv.getArgument(0)).setId(42L);
            return 1;
        });

        Long id = service.create(req("sales", "100", "6"));
        assertEquals(Long.valueOf(42L), id);

        ArgumentCaptor<FinInvoiceEntity> cap = ArgumentCaptor.forClass(FinInvoiceEntity.class);
        verify(invoiceMapper).insert(cap.capture());
        FinInvoiceEntity saved = cap.getValue();
        assertEquals("IV-TEST-1", saved.getDocNo());
        assertEquals(0, saved.getTaxAmount().compareTo(new BigDecimal("6.00")));
        assertEquals(0, saved.getTotalAmount().compareTo(new BigDecimal("106.00")));
        assertEquals("draft", saved.getStatus());
        assertEquals("manual", saved.getSourceType());
    }

    @Test
    void createRejectsUnknownTypeAndMissingPartner() {
        BizException badType = assertThrows(BizException.class,
                () -> service.create(req("other", "100", "6")));
        assertEquals(400, badType.getCode());

        when(customerMapper.selectById(7L)).thenReturn(null);
        BizException noCustomer = assertThrows(BizException.class,
                () -> service.create(req("sales", "100", "6")));
        assertEquals(404, noCustomer.getCode());

        when(supplierMapper.selectById(7L)).thenReturn(null);
        BizException noSupplier = assertThrows(BizException.class,
                () -> service.create(req("purchase", "100", "6")));
        assertEquals(404, noSupplier.getCode());
    }

    @Test
    void createRejectsBadTaxRate() {
        when(supplierMapper.selectById(7L)).thenReturn(new SupplierEntity());
        BizException e = assertThrows(BizException.class,
                () -> service.create(req("purchase", "100", "101")));
        assertEquals(400, e.getCode());
    }

    @Test
    void registerAndDeleteOnlyForDraft() {
        when(invoiceMapper.selectById(1L)).thenReturn(invoice(1L, "draft"));
        service.register(1L);
        ArgumentCaptor<FinInvoiceEntity> cap = ArgumentCaptor.forClass(FinInvoiceEntity.class);
        verify(invoiceMapper).updateById(cap.capture());
        assertEquals("registered", cap.getValue().getStatus());

        when(invoiceMapper.selectById(2L)).thenReturn(invoice(2L, "registered"));
        BizException dup = assertThrows(BizException.class, () -> service.register(2L));
        assertEquals(400, dup.getCode());
        BizException del = assertThrows(BizException.class, () -> service.delete(2L));
        assertEquals(400, del.getCode());

        when(invoiceMapper.selectById(3L)).thenReturn(null);
        BizException missing = assertThrows(BizException.class, () -> service.delete(3L));
        assertEquals(404, missing.getCode());
    }
}
