package com.aierp.module.ai.intent;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 确定性中文意图解析器（P4b 收尾，无 LLM 依赖、无 DB 依赖，可单测穷举）。
 *
 * <p>规则表（按优先级从上到下，先命中先返回；分数=关键词权重之和）：</p>
 * <pre>
 * submit_purchase_order  提交采购单/订单        → submit_purchase_order（R3）
 * create_purchase_order  建/开/下 + 采购单      → 草稿（缺物料/数量时列入 missing）
 * delivery_risk          交付/逾期/缺料/交期    → explain_delivery_risk
 * query_receivable       应收/回款/欠款         → list_overdue_ar
 * query_stock            库存/现存/余量         → -
 * slow_moving            呆滞/滞销/积压         → -
 * replenish              补货/采购建议          → -
 * query_events           事件/流水/操作记录      → list_events
 * query_metrics          指标/token/用量/费用    → query_metrics
 * query_sales            销售/出货/订单          → -
 * query_purchase         采购/到货              → -
 * query_payable          应付/付款              → -
 * finance_report         利润表/资产负债表/账龄  → -
 * greeting               你好/在吗              → -
 * help                   帮助/你能做什么         → -
 * </pre>
 */
@Component
public class IntentParser {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private record Rule(String intent, String label, String tool, String action,
                        String[] keywords, int weight) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("submit_purchase_order", "提交采购单", "submit_purchase_order",
                    "以当前用户身份提交采购单（R3，需人工确认）",
                    new String[]{"提交采购", "提交订单", "提交一下", "送审", "送签"}, 3),
            new Rule("create_purchase_order", "新建采购单", null,
                    "创建采购单草稿（需物料与数量）",
                    new String[]{"采购单", "采购订单", "订货", "下单采"}, 2),
            new Rule("delivery_risk", "交付风险分析", "explain_delivery_risk",
                    "分析订单交付风险（缺料/逾期/在途）",
                    new String[]{"交付风险", "交期", "缺料", "逾期", "赶不上", "风险订单"}, 2),
            new Rule("query_receivable", "应收查询", "list_overdue_ar",
                    "查询应收/超期应收",
                    new String[]{"应收", "回款", "欠款", "收钱", "赊销"}, 2),
            new Rule("query_stock", "库存查询", null,
                    "查询现存量/余量",
                    new String[]{"库存", "现存", "余量", "还有多少", "剩多少", "存货"}, 2),
            new Rule("slow_moving", "呆滞库存", null,
                    "查询呆滞/滞销库存",
                    new String[]{"呆滞", "滞销", "积压", "不动销", "临期"}, 3),
            new Rule("replenish", "补货建议", null,
                    "生成补货建议（安全库存口径）",
                    new String[]{"补货", "补什么", "采购建议", "该买"}, 2),
            new Rule("query_events", "事件流水", "list_events",
                    "查询业务事件流水",
                    new String[]{"事件", "流水", "操作记录", "谁改"}, 2),
            new Rule("query_metrics", "AI 指标", "query_metrics",
                    "查询 AI 用量/费用/延迟指标",
                    new String[]{"指标", "token", "用量", "费用", "延迟", "花了多少"}, 2),
            new Rule("query_sales", "销售查询", null,
                    "查询销售/出货情况",
                    new String[]{"销售", "出货", "卖了", "卖了多少", "营业额"}, 2),
            new Rule("query_purchase", "采购查询", null,
                    "查询采购/到货情况",
                    new String[]{"采购", "到货", "买了"}, 1),
            new Rule("query_payable", "应付查询", null,
                    "查询应付/待付款",
                    new String[]{"应付", "付款", "该付"}, 2),
            new Rule("finance_report", "财务报表", null,
                    "查询财务报表（试算平衡/利润表/资产负债表/账龄）",
                    new String[]{"利润表", "资产负债表", "试算平衡", "账龄", "财务报表", "三大表"}, 2),
            new Rule("greeting", "问候", null, "打招呼",
                    new String[]{"你好", "您好", "在吗", "hi", "hello"}, 1),
            new Rule("help", "功能帮助", null, "介绍能力范围",
                    new String[]{"帮助", "你能做什么", "功能", "怎么用", "会什么"}, 1)
    );

    private static final Pattern DATE_ISO = Pattern.compile("(20\\d{2})[-/年](\\d{1,2})[-/月](\\d{1,2})日?");
    private static final Pattern ORDER_NO = Pattern.compile("\\b([A-Z]{2,4}-\\d{5,})\\b");
    private static final Pattern QTY = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:个|件|台|吨|千克|公斤|kg|米|箱|批|套|pcs)?");
    private static final Pattern AMOUNT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:元|块|万元|万)");
    private static final Pattern WAREHOUSE = Pattern.compile("([一-龥A-Za-z0-9]{2,8}?(?:仓库|仓))");
    private static final Pattern MATERIAL = Pattern.compile("([一-龥A-Za-z0-9\\-]{2,15}?)的(?:库存|物料|现货|余量)");
    private static final Pattern MATERIAL2 = Pattern.compile("(?:物料|材料|货品)\\s*[:：]?\\s*([一-龥A-Za-z0-9\\-]{2,15})");
    private static final Pattern CUSTOMER = Pattern.compile("(?:客户|对方)\\s*[:：]?\\s*([一-龥A-Za-z0-9]{2,15})");
    /** 句首客套/疑问动词，物料名抽取前先剥掉（「查一下轴承钢的库存」→「轴承钢的库存」） */
    private static final Pattern LEADING_VERBS = Pattern.compile(
            "^(?:帮我|麻烦您|麻烦|请|我想|我要|请问|给咱|看看)+|^(?:查一下|查询|查下|查查|看看|看下|问一下|问下|了解下|了解一下|瞅瞅)");
    /** 客户名尾部停用词（「示例客户欠款多少」→「示例客户」） */
    private static final Pattern NAME_TAIL = Pattern.compile("(欠款|款项|多少钱|多少|情况|余额|有|还|是|吗|呢|了|款)+$");

    /**
     * 解析自然语言文本。
     *
     * @param text 用户输入（可为空）
     * @return 结构化意图（unknown 兜底）
     */
    public StructuredIntent parse(String text) {
        StructuredIntent out = new StructuredIntent();
        out.setRaw(text);
        String t = text == null ? "" : text.trim().toLowerCase();
        if (t.isEmpty()) {
            return unknown(out);
        }

        Rule best = null;
        int bestScore = 0;
        int bestHits = 0;
        for (Rule r : RULES) {
            int score = 0;
            int hits = 0;
            for (String kw : r.keywords()) {
                if (t.contains(kw.toLowerCase())) {
                    score += r.weight();
                    hits++;
                }
            }
            // 同分时命中关键词多者优先（如「采购订单到货了吗」→ 查询而非建单），仍同分按规则表顺序
            if (score > bestScore || (score == bestScore && score > 0 && hits > bestHits)) {
                bestScore = score;
                bestHits = hits;
                best = r;
            }
        }
        if (best == null) {
            return unknown(out);
        }
        out.setIntent(best.intent());
        out.setLabel(best.label());
        out.setSuggestedTool(best.tool());
        out.setSuggestedAction(best.action());
        out.setConfidence(bestScore >= 2 * best.weight() ? "high" : "medium");

        extractEntities(out, t, text);

        // 执行前必填项校验
        switch (best.intent()) {
            case "create_purchase_order" -> {
                if (!out.getEntities().containsKey("material")) {
                    out.addMissing("material");
                }
                if (!out.getEntities().containsKey("qty")) {
                    out.addMissing("qty");
                }
                if (out.getMissing().isEmpty()) {
                    out.setSuggestedAction("创建采购单草稿：" + out.getEntities().get("material")
                            + " × " + out.getEntities().get("qty"));
                }
            }
            case "submit_purchase_order" -> {
                if (!out.getEntities().containsKey("orderNo")) {
                    out.addMissing("orderNo");
                }
            }
            default -> {
            }
        }
        return out;
    }

    private StructuredIntent unknown(StructuredIntent out) {
        out.setIntent("unknown");
        out.setLabel("未识别");
        out.setConfidence("low");
        out.setSuggestedTool(null);
        out.setSuggestedAction("无法确定性识别，可改述或转人工对话");
        return out;
    }

    private void extractEntities(StructuredIntent out, String lower, String original) {
        String cleaned = LEADING_VERBS.matcher(original).replaceFirst("");
        Matcher m = MATERIAL.matcher(cleaned);
        if (m.find()) {
            out.addEntity("material", m.group(1));
        } else {
            m = MATERIAL2.matcher(cleaned);
            if (m.find()) {
                out.addEntity("material", m.group(1));
            }
        }
        m = ORDER_NO.matcher(original);
        if (m.find()) {
            out.addEntity("orderNo", m.group(1));
        }
        m = AMOUNT.matcher(original);
        if (m.find()) {
            out.addEntity("amount", m.group(1) + (original.contains("万元") || original.contains("万") ? "万元" : "元"));
        }
        m = WAREHOUSE.matcher(original);
        if (m.find()) {
            out.addEntity("warehouse", m.group(1));
        }
        m = CUSTOMER.matcher(original);
        if (m.find()) {
            out.addEntity("customer", NAME_TAIL.matcher(m.group(1)).replaceAll(""));
        }
        // 数量：取第一个裸数字（采购场景）
        if (out.getIntent().startsWith("create") || out.getIntent().equals("query_stock")) {
            m = QTY.matcher(original);
            if (m.find()) {
                out.addEntity("qty", m.group(1));
            }
        }
        // 日期
        m = DATE_ISO.matcher(original);
        if (m.find()) {
            out.addEntity("date", LocalDate.of(
                    Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)))
                    .format(DATE_FMT));
        } else if (lower.contains("今天") || lower.contains("今日")) {
            out.addEntity("date", LocalDate.now().format(DATE_FMT));
        } else if (lower.contains("本周") || lower.contains("这周")) {
            out.addEntity("dateRange", "本周");
        } else if (lower.contains("上周")) {
            out.addEntity("dateRange", "上周");
        } else if (lower.contains("本月") || lower.contains("这个月")) {
            out.addEntity("dateRange", "本月");
        } else if (lower.contains("上月") || lower.contains("上个月")) {
            out.addEntity("dateRange", "上月");
        } else if (lower.contains("最近7天") || lower.contains("近7天") || lower.contains("近七天")) {
            out.addEntity("dateRange", "最近7天");
        } else if (lower.contains("最近30天") || lower.contains("近30天") || lower.contains("近三十天")) {
            out.addEntity("dateRange", "最近30天");
        }
    }

    /** 供测试/文档：全部意图编码。 */
    public static List<String> allIntents() {
        List<String> codes = new ArrayList<>(RULES.size() + 1);
        RULES.forEach(r -> codes.add(r.intent()));
        codes.add("unknown");
        return codes;
    }

    /** 供测试：规则中文名。 */
    public static LinkedHashMap<String, String> intentLabels() {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        RULES.forEach(r -> m.put(r.intent(), r.label()));
        m.put("unknown", "未识别");
        return m;
    }
}
