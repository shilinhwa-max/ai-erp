package com.aierp.module.print.service;

import com.aierp.module.base.entity.CustomerEntity;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.entity.SupplierEntity;
import com.aierp.module.base.mapper.CustomerMapper;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.base.mapper.UnitMapper;
import com.aierp.module.base.mapper.WarehouseMapper;
import com.aierp.module.print.dto.TemplateSaveReq;
import com.aierp.module.print.entity.PrintTemplateEntity;
import com.aierp.module.print.mapper.PrintTemplateMapper;
import com.aierp.module.purchase.entity.PurOrderEntity;
import com.aierp.module.purchase.entity.PurOrderItemEntity;
import com.aierp.module.purchase.mapper.PurOrderItemMapper;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import com.aierp.module.sale.entity.SalOrderEntity;
import com.aierp.module.sale.entity.SalOrderItemEntity;
import com.aierp.module.sale.mapper.SalOrderItemMapper;
import com.aierp.module.sale.mapper.SalOrderMapper;
import com.aierp.module.system.entity.SysUser;
import com.aierp.module.system.mapper.SysUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import freemarker.cache.StringTemplateLoader;
import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import freemarker.template.Version;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.xhtmlrenderer.pdf.ITextRenderer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 打印模板引擎：FreeMarker 模板 + 单据数据绑定 → HTML / PDF。
 *
 * <p>约定：数据模型中的所有字符串值在放入模型前已做 XML 转义，
 * 因此自定义模板直接写 {@code ${doc.xxx}} 即可，<b>不要</b>再叠加 {@code ?html}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PrintService {

    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String[] DIGITS = {"零", "壹", "贰", "叁", "肆", "伍", "陆", "柒", "捌", "玖"};
    private static final String[] UNITS = {"", "拾", "佰", "仟"};
    private static final String[] SECTIONS = {"", "万", "亿", "万亿"};

    private final PrintTemplateMapper templateMapper;
    private final PurOrderMapper purOrderMapper;
    private final PurOrderItemMapper purItemMapper;
    private final SalOrderMapper salOrderMapper;
    private final SalOrderItemMapper salItemMapper;
    private final MaterialMapper materialMapper;
    private final UnitMapper unitMapper;
    private final SupplierMapper supplierMapper;
    private final CustomerMapper customerMapper;
    private final WarehouseMapper warehouseMapper;
    private final SysUserMapper sysUserMapper;

    private final Configuration fm = buildFreemarker();

    private static Configuration buildFreemarker() {
        Configuration cfg = new Configuration(new Version(2, 3, 33));
        cfg.setTemplateLoader(new StringTemplateLoader());
        cfg.setDefaultEncoding("UTF-8");
        cfg.setLogTemplateExceptions(false);
        cfg.setWrapUncheckedExceptions(true);
        return cfg;
    }

    // ---------- 模板 CRUD ----------

    public List<PrintTemplateEntity> list(String bizType) {
        LambdaQueryWrapper<PrintTemplateEntity> q = new LambdaQueryWrapper<>();
        if (bizType != null && !bizType.isBlank()) {
            q.eq(PrintTemplateEntity::getBizType, bizType);
        }
        q.orderByDesc(PrintTemplateEntity::getIsDefault).orderByDesc(PrintTemplateEntity::getCreateTime);
        return templateMapper.selectList(q);
    }

    public PrintTemplateEntity get(Long id) {
        return templateMapper.selectById(id);
    }

    @org.springframework.transaction.annotation.Transactional
    public PrintTemplateEntity save(TemplateSaveReq req, Long userId) {
        String code = req.getCode();
        boolean create;
        PrintTemplateEntity t;
        if (code != null && !code.isBlank()) {
            t = templateMapper.selectOne(new LambdaQueryWrapper<PrintTemplateEntity>()
                    .eq(PrintTemplateEntity::getCode, code));
            create = (t == null);
            if (create) {
                t = new PrintTemplateEntity();
                t.setCode(code);
            }
        } else {
            t = new PrintTemplateEntity();
            t.setCode("TPL_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
            create = true;
        }
        t.setName(req.getName());
        t.setBizType(req.getBizType());
        t.setContent(req.getContent());
        t.setPaper(req.getPaper() == null || req.getPaper().isBlank() ? "A4" : req.getPaper());
        t.setIsDefault(req.getIsDefault() == null ? 0 : req.getIsDefault());
        t.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        t.setRemark(req.getRemark());
        if (create) {
            templateMapper.insert(t);
        } else {
            templateMapper.updateById(t);
        }
        if (Objects.equals(t.getIsDefault(), 1)) {
            uniqDefault(t.getBizType(), t.getId());
        }
        return t;
    }

    public PrintTemplateEntity update(Long id, TemplateSaveReq req, Long userId) {
        PrintTemplateEntity t = templateMapper.selectById(id);
        if (t == null) {
            throw new IllegalStateException("模板不存在：" + id);
        }
        if (req.getName() != null) {
            t.setName(req.getName());
        }
        if (req.getBizType() != null) {
            t.setBizType(req.getBizType());
        }
        if (req.getContent() != null) {
            t.setContent(req.getContent());
        }
        if (req.getPaper() != null && !req.getPaper().isBlank()) {
            t.setPaper(req.getPaper());
        }
        if (req.getIsDefault() != null) {
            t.setIsDefault(req.getIsDefault());
        }
        if (req.getStatus() != null) {
            t.setStatus(req.getStatus());
        }
        if (req.getRemark() != null) {
            t.setRemark(req.getRemark());
        }
        templateMapper.updateById(t);
        if (Objects.equals(t.getIsDefault(), 1)) {
            uniqDefault(t.getBizType(), t.getId());
        }
        return t;
    }

    private void uniqDefault(String bizType, Long keepId) {
        List<PrintTemplateEntity> all = templateMapper.selectList(new LambdaQueryWrapper<PrintTemplateEntity>()
                .eq(PrintTemplateEntity::getBizType, bizType));
        for (PrintTemplateEntity e : all) {
            if (!e.getId().equals(keepId) && Objects.equals(e.getIsDefault(), 1)) {
                e.setIsDefault(0);
                templateMapper.updateById(e);
            }
        }
    }

    public void delete(Long id) {
        templateMapper.deleteById(id);
    }

    // ---------- 渲染 / 导出 ----------

    public String renderHtml(String bizType, Long bizId, String code, Long printUserId) {
        PrintTemplateEntity tpl = resolveTemplate(bizType, code);
        Map<String, Object> model = buildModel(bizType, bizId, printUserId);
        return process(tpl.getContent(), model);
    }

    public byte[] exportPdf(String bizType, Long bizId, String code, Long printUserId) {
        String html = renderHtml(bizType, bizId, code, printUserId);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ITextRenderer renderer = new ITextRenderer();
            renderer.setDocumentFromString(html);
            renderer.layout();
            renderer.createPDF(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("PDF 生成失败：" + e.getMessage(), e);
        }
    }

    private PrintTemplateEntity resolveTemplate(String bizType, String code) {
        if (code != null && !code.isBlank()) {
            PrintTemplateEntity t = templateMapper.selectOne(new LambdaQueryWrapper<PrintTemplateEntity>()
                    .eq(PrintTemplateEntity::getCode, code));
            if (t != null) {
                return t;
            }
        }
        PrintTemplateEntity def = templateMapper.selectOne(new LambdaQueryWrapper<PrintTemplateEntity>()
                .eq(PrintTemplateEntity::getBizType, bizType)
                .orderByDesc(PrintTemplateEntity::getIsDefault)
                .last("LIMIT 1"));
        if (def == null) {
            throw new IllegalStateException("未找到单据类型 [" + bizType + "] 的打印模板");
        }
        return def;
    }

    private String process(String content, Map<String, Object> model) {
        try {
            String name = "__print_" + UUID.randomUUID();
            ((StringTemplateLoader) fm.getTemplateLoader()).putTemplate(name, content);
            Template tpl = fm.getTemplate(name);
            StringWriter sw = new StringWriter();
            tpl.process(model, sw);
            return sw.toString();
        } catch (TemplateException | IOException e) {
            throw new IllegalStateException("模板渲染失败：" + e.getMessage(), e);
        }
    }

    // ---------- 数据模型 ----------

    private Map<String, Object> buildModel(String bizType, Long bizId, Long printUserId) {
        Map<String, Object> doc = new LinkedHashMap<>();
        List<Map<String, Object>> items = new ArrayList<>();
        BigDecimal total;
        BigDecimal tax;
        BigDecimal net;
        String remark;
        String printUser = userName(printUserId);

        if ("pur_order".equals(bizType)) {
            PurOrderEntity o = purOrderMapper.selectById(bizId);
            if (o == null) {
                throw new IllegalStateException("采购单不存在：" + bizId);
            }
            doc.put("docNo", esc(o.getDocNo()));
            doc.put("orderDate", fmt(o.getOrderDate()));
            doc.put("expectDate", fmt(o.getExpectDate()));
            doc.put("statusLabel", statusLabel(o.getStatus()));
            doc.put("partnerName", esc(supplierName(o.getSupplierId())));
            doc.put("warehouseName", esc(warehouseName(o.getWarehouseId())));
            doc.put("printUser", esc(printUser));
            doc.put("remark", nz(o.getRemark()));
            total = o.getTotalAmount();
            tax = o.getTaxAmount();
            net = o.getNetAmount();
            for (PurOrderItemEntity it : purItems(bizId)) {
                items.add(itemMap(it.getLineNo(), it.getMaterialId(), it.getQty(), it.getPrice(), it.getAmount(), it.getRemark()));
            }
        } else if ("sal_order".equals(bizType)) {
            SalOrderEntity o = salOrderMapper.selectById(bizId);
            if (o == null) {
                throw new IllegalStateException("销售单不存在：" + bizId);
            }
            doc.put("docNo", esc(o.getDocNo()));
            doc.put("orderDate", fmt(o.getOrderDate()));
            doc.put("expectDate", fmt(o.getExpectDate()));
            doc.put("statusLabel", statusLabel(o.getStatus()));
            doc.put("partnerName", esc(customerName(o.getCustomerId())));
            doc.put("warehouseName", esc(warehouseName(o.getWarehouseId())));
            doc.put("printUser", esc(printUser));
            doc.put("remark", nz(o.getRemark()));
            total = o.getTotalAmount();
            tax = o.getTaxAmount();
            net = o.getNetAmount();
            for (SalOrderItemEntity it : salItems(bizId)) {
                items.add(itemMap(it.getLineNo(), it.getMaterialId(), it.getQty(), it.getPrice(), it.getAmount(), it.getRemark()));
            }
        } else {
            throw new IllegalStateException("暂不支持的单据类型：" + bizType);
        }

        doc.put("totalAmount", money(total));
        doc.put("taxAmount", money(tax));
        doc.put("netAmount", money(net));
        doc.put("amountInWords", esc(amountInWords(net)));

        Map<String, Object> model = new LinkedHashMap<>();
        model.put("doc", doc);
        model.put("items", items);
        model.put("itemCount", items.size());
        model.put("printDate", LocalDateTime.now().format(DT));
        Map<String, Object> company = new LinkedHashMap<>();
        company.put("name", "AI-ERP");
        model.put("company", company);
        return model;
    }

    private List<PurOrderItemEntity> purItems(Long orderId) {
        return purItemMapper.selectList(new LambdaQueryWrapper<PurOrderItemEntity>()
                .eq(PurOrderItemEntity::getOrderId, orderId)
                .orderByAsc(PurOrderItemEntity::getLineNo));
    }

    private List<SalOrderItemEntity> salItems(Long orderId) {
        return salItemMapper.selectList(new LambdaQueryWrapper<SalOrderItemEntity>()
                .eq(SalOrderItemEntity::getOrderId, orderId)
                .orderByAsc(SalOrderItemEntity::getLineNo));
    }

    private Map<String, Object> itemMap(Integer lineNo, Long materialId, BigDecimal qty, BigDecimal price, BigDecimal amount, String remark) {
        Map<String, Object> m = new LinkedHashMap<>();
        MaterialEntity mat = materialId == null ? null : materialMapper.selectById(materialId);
        m.put("lineNo", lineNo == null ? "" : lineNo);
        m.put("materialCode", esc(mat == null ? "" : mat.getCode()));
        m.put("materialName", esc(mat == null ? "" : mat.getName()));
        m.put("spec", esc(mat == null ? "" : mat.getSpec()));
        m.put("unitName", "");
        m.put("qty", esc(qty(qty)));
        m.put("price", esc(money(price)));
        m.put("amount", esc(money(amount)));
        m.put("remark", nz(remark));
        return m;
    }

    // ---------- 辅助 ----------

    private String userName(Long id) {
        if (id == null) {
            return "";
        }
        SysUser u = sysUserMapper.selectById(id);
        if (u == null) {
            return "";
        }
        return (u.getRealName() != null && !u.getRealName().isBlank()) ? u.getRealName() : u.getUsername();
    }

    private String supplierName(Long id) {
        if (id == null) {
            return "";
        }
        SupplierEntity s = supplierMapper.selectById(id);
        return s == null ? "" : s.getName();
    }

    private String customerName(Long id) {
        if (id == null) {
            return "";
        }
        CustomerEntity c = customerMapper.selectById(id);
        return c == null ? "" : c.getName();
    }

    private String warehouseName(Long id) {
        if (id == null) {
            return "";
        }
        var w = warehouseMapper.selectById(id);
        return w == null ? "" : w.getName();
    }

    private static String fmt(LocalDate d) {
        return d == null ? "" : d.toString();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String nz(String s) {
        return esc(s == null ? "" : s);
    }

    private static String money(BigDecimal v) {
        if (v == null) {
            return "0.00";
        }
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String qty(BigDecimal v) {
        if (v == null) {
            return "0";
        }
        return v.stripTrailingZeros().toPlainString();
    }

    private static String statusLabel(String s) {
        if (s == null) {
            return "";
        }
        switch (s) {
            case "draft": return "草稿";
            case "confirmed": return "已确认";
            case "approved": return "已审核";
            case "posted": return "已过账";
            case "in_progress": return "进行中";
            case "completed": return "已完成";
            case "closed": return "已关闭";
            case "cancelled":
            case "void": return "已作废";
            default: return esc(s);
        }
    }

    // ---------- 金额大写 ----------

    public static String amountInWords(BigDecimal amount) {
        if (amount == null) {
            return "零元整";
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);
        boolean neg = amount.signum() < 0;
        BigDecimal abs = amount.abs();
        long totalFen = abs.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValue();
        if (totalFen == 0) {
            return "零元整";
        }
        long fen = totalFen % 100;
        long yuan = totalFen / 100;
        StringBuilder sb = new StringBuilder();
        if (neg) {
            sb.append("负");
        }
        if (yuan > 0) {
            sb.append(convertInteger(yuan)).append("元");
        }
        if (fen == 0) {
            sb.append("整");
        } else {
            int jiao = (int) (fen / 10);
            int cents = (int) (fen % 10);
            if (jiao > 0) {
                sb.append(DIGITS[jiao]).append("角");
            } else if (yuan > 0) {
                sb.append("零");
            }
            if (cents > 0) {
                sb.append(DIGITS[cents]).append("分");
            }
        }
        return sb.toString();
    }

    private static String convertInteger(long yuan) {
        if (yuan == 0) {
            return "零";
        }
        long n = yuan;
        List<Long> groups = new ArrayList<>();
        while (n > 0) {
            groups.add(n % 10000);
            n /= 10000;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = groups.size() - 1; i >= 0; i--) {
            long g = groups.get(i);
            if (g == 0) {
                boolean hasLower = false;
                for (int j = i - 1; j >= 0; j--) {
                    if (groups.get(j) > 0) {
                        hasLower = true;
                        break;
                    }
                }
                if (hasLower && (sb.length() == 0 || sb.charAt(sb.length() - 1) != '零')) {
                    sb.append("零");
                }
                continue;
            }
            sb.append(convertSection4((int) g)).append(SECTIONS[i]);
        }
        return sb.toString();
    }

    private static String convertSection4(int n) {
        int[] ds = {n / 1000, (n / 100) % 10, (n / 10) % 10, n % 10};
        StringBuilder sb = new StringBuilder();
        boolean pendingZero = false;
        for (int i = 0; i < 4; i++) {
            int d = ds[i];
            if (d == 0) {
                if (sb.length() > 0) {
                    pendingZero = true;
                }
            } else {
                if (pendingZero && sb.length() > 0) {
                    sb.append("零");
                }
                sb.append(DIGITS[d]).append(UNITS[3 - i]);
                pendingZero = false;
            }
        }
        return sb.toString();
    }
}
