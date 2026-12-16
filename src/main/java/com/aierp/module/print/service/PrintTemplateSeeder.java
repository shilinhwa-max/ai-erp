package com.aierp.module.print.service;

import com.aierp.module.print.entity.PrintTemplateEntity;
import com.aierp.module.print.mapper.PrintTemplateMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 内置默认打印模板的幂等初始化（PO_STANDARD / SO_STANDARD）。
 * 仅在对应编码模板缺失时写入，不会覆盖用户已修改的版本。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PrintTemplateSeeder implements ApplicationRunner {

    private final PrintTemplateMapper templateMapper;

    @Override
    public void run(ApplicationArguments args) {
        seed("PO_STANDARD", "采购订单（标准）", "pur_order", "系统内置采购订单标准模板", PO_TEMPLATE);
        seed("SO_STANDARD", "销售订单（标准）", "sal_order", "系统内置销售订单标准模板", SO_TEMPLATE);
    }

    private void seed(String code, String name, String bizType, String remark, String content) {
        Long cnt = templateMapper.selectCount(new LambdaQueryWrapper<PrintTemplateEntity>()
                .eq(PrintTemplateEntity::getCode, code));
        if (cnt != null && cnt > 0) {
            return;
        }
        PrintTemplateEntity t = new PrintTemplateEntity();
        t.setCode(code);
        t.setName(name);
        t.setBizType(bizType);
        t.setPaper("A4");
        t.setContent(content);
        t.setIsDefault(1);
        t.setStatus(1);
        t.setRemark(remark);
        templateMapper.insert(t);
        log.info("已初始化默认打印模板：{}", code);
    }

    private static final String COMMON_CSS = """
        @page { size: A4; margin: 16mm 14mm; }
        body { font-family: "Microsoft YaHei", SimSun, sans-serif; font-size: 12px; color: #000; }
        h1 { text-align: center; font-size: 20px; margin: 0 0 2px; letter-spacing: 6px; }
        .sub { text-align: center; color: #666; margin-bottom: 10px; }
        table { width: 100%; border-collapse: collapse; }
        .info td { padding: 4px 6px; border: 1px solid #000; }
        .items th, .items td { border: 1px solid #000; padding: 5px 5px; text-align: center; }
        .items th { background: #eef2f7; font-weight: 600; }
        .r { text-align: right; }
        .total td { border: 1px solid #000; padding: 5px 6px; }
        .sign td { padding: 22px 6px; width: 25%; }
        .note { color: #666; margin-top: 10px; font-size: 11px; }
        """;

    private static final String DOC_BODY = """
        <h1>${docTitle}</h1>
        <div class="sub">单号：${doc.docNo} &#160;|&#160; 打印日期：${printDate}</div>
        <table class="info">
        <tr><td style="width:34%">${partyLabel}：${doc.partnerName}</td><td style="width:33%">单据日期：${doc.orderDate}</td><td>${expectLabel}：${doc.expectDate}</td></tr>
        <tr><td>收货仓库：${doc.warehouseName}</td><td>单据状态：${doc.statusLabel}</td><td>制单人：${doc.printUser}</td></tr>
        </table>
        <br/>
        <table class="items"><thead><tr>
        <th style="width:6%">行</th><th style="width:16%">物料编码</th><th>物料名称</th>
        <th style="width:16%">规格型号</th><th style="width:8%">单位</th>
        <th style="width:10%" class="r">数量</th><th style="width:10%" class="r">单价</th><th style="width:12%" class="r">金额</th>
        </tr></thead><tbody>
        <#list items as it>
        <tr><td>${it.lineNo}</td><td>${it.materialCode}</td><td style="text-align:left">${it.materialName}</td>
        <td>${it.spec}</td><td>${it.unitName}</td><td class="r">${it.qty}</td><td class="r">${it.price}</td><td class="r">${it.amount}</td></tr>
        </#list>
        </tbody></table>
        <table class="total">
        <tr><td class="r" style="width:72%">价税合计：</td><td class="r">¥ ${doc.netAmount}</td></tr>
        <tr><td class="r">金额合计（不含税）：</td><td class="r">¥ ${doc.totalAmount}</td></tr>
        <tr><td class="r">税额合计：</td><td class="r">¥ ${doc.taxAmount}</td></tr>
        <tr><td class="r">金额大写：</td><td>${doc.amountInWords}</td></tr>
        </table>
        <table class="sign"><tr><td>制单：${doc.printUser}</td><td>审核：</td><td>${ownerLabel}：</td><td>${signLabel}</td></tr></table>
        <div class="note">备注：${doc.remark}<br/>由 AI-ERP 打印模板引擎生成 · ${company.name}</div>
        """;

    private static String build(String title, String party, String expect, String owner, String sign) {
        String body = DOC_BODY
                .replace("${docTitle}", title)
                .replace("${partyLabel}", party)
                .replace("${expectLabel}", expect)
                .replace("${ownerLabel}", owner)
                .replace("${signLabel}", sign);
        return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\"/><title>" + title + "</title><style>"
                + COMMON_CSS + "</style></head><body>" + body + "</body></html>";
    }

    private static final String PO_TEMPLATE = build("采购订单", "供应商", "预计到货", "采购负责人", "供应商签收：");

    private static final String SO_TEMPLATE = build("销售订单", "客户", "预计发货", "销售负责人", "客户签收：");
}
