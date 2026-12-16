package com.aierp.module.print;

import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.print.dto.TemplateSaveReq;
import com.aierp.module.print.service.PrintService;
import com.aierp.module.purchase.entity.PurOrderEntity;
import com.aierp.module.purchase.entity.PurOrderItemEntity;
import com.aierp.module.purchase.mapper.PurOrderItemMapper;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Sql(scripts = "/sql/clean-print.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class PrintServiceTest {

    @Autowired
    PrintService service;

    @Autowired
    PurOrderMapper purOrderMapper;

    @Autowired
    PurOrderItemMapper purItemMapper;

    @Autowired
    MaterialMapper materialMapper;

    // ---------- 金额大写（纯函数） ----------

    @Test
    void amountInWords() {
        assertEquals("壹佰壹拾叁元整", PrintService.amountInWords(new BigDecimal("113.00")));
        assertEquals("壹佰零伍元零伍分", PrintService.amountInWords(new BigDecimal("105.05")));
        assertEquals("伍元整", PrintService.amountInWords(new BigDecimal("5")));
        assertEquals("伍角陆分", PrintService.amountInWords(new BigDecimal("0.56")));
        assertEquals("零元整", PrintService.amountInWords(new BigDecimal("0.00")));
        assertEquals("壹佰万元整", PrintService.amountInWords(new BigDecimal("1000000")));
        assertEquals("负壹佰元整", PrintService.amountInWords(new BigDecimal("-100")));
    }

    // ---------- 渲染 + PDF 导出（真实单据） ----------

    private long seedOrder() {
        MaterialEntity m = new MaterialEntity();
        m.setCode("PRNT_TEST-M1");
        m.setName("测试物料&特殊");
        m.setSpec("<D20>");
        m.setPrice(new BigDecimal("50.00"));
        m.setCostPrice(new BigDecimal("30.00"));
        m.setSafetyStock(new BigDecimal("10"));
        m.setStatus(1);
        materialMapper.insert(m);

        PurOrderEntity o = new PurOrderEntity();
        o.setDocNo("PRNT_TEST-PO-1");
        o.setSupplierId(1L);
        o.setWarehouseId(1L);
        o.setOrderDate(LocalDate.of(2026, 10, 20));
        o.setStatus("confirmed");
        o.setTotalAmount(new BigDecimal("100.00"));
        o.setTaxRate(new BigDecimal("13"));
        o.setTaxAmount(new BigDecimal("13.00"));
        o.setNetAmount(new BigDecimal("113.00"));
        o.setRemark("备注&符<号>测试");
        purOrderMapper.insert(o);

        PurOrderItemEntity it = new PurOrderItemEntity();
        it.setOrderId(o.getId());
        it.setLineNo(1);
        it.setMaterialId(m.getId());
        it.setQty(new BigDecimal("2"));
        it.setPrice(new BigDecimal("50.00"));
        it.setAmount(new BigDecimal("100.00"));
        purItemMapper.insert(it);
        return o.getId();
    }

    private TemplateSaveReq tpl(String content) {
        TemplateSaveReq req = new TemplateSaveReq();
        req.setCode("PRNT_TEST_TPL");
        req.setName("测试模板");
        req.setBizType("pur_order");
        req.setContent(content);
        req.setIsDefault(1);
        req.setStatus(1);
        return req;
    }

    @Test
    void renderAndPdf() {
        Long orderId = seedOrder();
        service.save(tpl("<html><body>NO:${doc.docNo} SL:${doc.statusLabel} UP:${doc.amountInWords} "
                + "ITEMS:<#list items as it>${it.lineNo}:${it.materialName}:${it.spec}:${it.amount};</#list>"
                + "</body></html>"), 1L);

        String html = service.renderHtml("pur_order", orderId, "PRNT_TEST_TPL", 1L);
        assertTrue(html.contains("NO:PRNT_TEST-PO-1"), html);
        assertTrue(html.contains("SL:已确认"), html);
        assertTrue(html.contains("UP:壹佰壹拾叁元"), html);
        assertTrue(html.contains("1:测试物料&"), html);
        // 数据值应已做 XML 转义（& < > 均被转义）
        assertTrue(html.contains("测试物料&amp;特殊"), html);
        assertTrue(html.contains("&lt;D20&gt;"), html);

        byte[] pdf = service.exportPdf("pur_order", orderId, "PRNT_TEST_TPL", 1L);
        assertTrue(pdf.length > 200, "PDF 太小： " + pdf.length);
        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    void defaultTemplateResolvedByBizType() {
        Long orderId = seedOrder();
        service.save(tpl("<html><body>DEF:${doc.docNo}</body></html>"), 1L);
        // 不传 code → 回落到该 biz_type 默认模板
        String html = service.renderHtml("pur_order", orderId, null, 1L);
        assertTrue(html.contains("DEF:PRNT_TEST-PO-1"), html);
    }

    @Test
    void unsupportedDocRejected() {
        assertThrows(IllegalStateException.class, () -> service.renderHtml("mfg_order", 1L, null, 1L));
    }
}
