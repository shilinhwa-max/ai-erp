package com.aierp.common.security;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * C03 统一权限编码目录（流程文件 §5 步骤 2.1 / R-06）。
 *
 * 编码规范：{@code <module>:<action>}，action 取 read / write / approve / use。
 * 匹配规则见 {@link PermissionService#matches}：
 * - {@code *} 匹配全部（ADMIN）
 * - {@code module:*} 匹配该模块任意权限
 * - 精确匹配
 *
 * 入口授权在 Controller 使用 {@code @PreAuthorize("@authz.check('<code>')")}；
 * 高风险操作（审批/过账/核销）对应 approve 级别。
 */
public final class Permissions {

    private Permissions() {
    }

    // 基础资料
    public static final String BASE_READ = "base:read";
    public static final String BASE_WRITE = "base:write";
    // 采购
    public static final String PURCHASE_READ = "purchase:read";
    public static final String PURCHASE_WRITE = "purchase:write";
    public static final String PURCHASE_APPROVE = "purchase:approve";
    // 销售
    public static final String SALE_READ = "sale:read";
    public static final String SALE_WRITE = "sale:write";
    public static final String SALE_APPROVE = "sale:approve";
    // 库存
    public static final String INVENTORY_READ = "inventory:read";
    public static final String INVENTORY_WRITE = "inventory:write";
    // 生产制造（write=建单，approve=下达/过账）
    public static final String MFG_READ = "mfg:read";
    public static final String MFG_WRITE = "mfg:write";
    public static final String MFG_APPROVE = "mfg:approve";
    // 客户协同 CRM
    public static final String CRM_READ = "crm:read";
    public static final String CRM_WRITE = "crm:write";
    public static final String CRM_APPROVE = "crm:approve";
    // 人力资源
    public static final String HR_READ = "hr:read";
    public static final String HR_WRITE = "hr:write";
    public static final String HR_APPROVE = "hr:approve";
    // 财务（write=开单，approve=提交/审批/过账核销）
    public static final String FINANCE_READ = "finance:read";
    public static final String FINANCE_WRITE = "finance:write";
    public static final String FINANCE_APPROVE = "finance:approve";
    // 事件与报表
    public static final String EVENT_READ = "event:read";
    public static final String EVENT_WRITE = "event:write";
    public static final String REPORT_READ = "report:read";
    // AI
    public static final String AI_USE = "ai:use";
    // 界面个性化
    public static final String VIEWPREF_USE = "viewpref:use";
    // 模块注册表（改名/显隐）
    public static final String MODULE_MANAGE = "module:manage";

    /** 编码 → 中文说明（供角色授权界面与审计展示） */
    public static Map<String, String> catalog() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(BASE_READ, "基础资料-查询");
        m.put(BASE_WRITE, "基础资料-增删改");
        m.put(PURCHASE_READ, "采购-查询");
        m.put(PURCHASE_WRITE, "采购-开单/提交");
        m.put(PURCHASE_APPROVE, "采购-审批/关闭/入库过账");
        m.put(SALE_READ, "销售-查询");
        m.put(SALE_WRITE, "销售-开单/提交");
        m.put(SALE_APPROVE, "销售-审批/关闭/出库过账");
        m.put(INVENTORY_READ, "库存-查询");
        m.put(INVENTORY_WRITE, "库存-出入库变更");
        m.put(MFG_READ, "生产-查询");
        m.put(MFG_WRITE, "生产-建单/维护");
        m.put(MFG_APPROVE, "生产-下达/领退料过账/完工入库");
        m.put(CRM_READ, "客户协同-查询");
        m.put(CRM_WRITE, "客户协同-商机/跟进/合同维护");
        m.put(CRM_APPROVE, "客户协同-商机赢单/合同生效");
        m.put(HR_READ, "人力资源-查询");
        m.put(HR_WRITE, "人力资源-员工/薪资维护");
        m.put(HR_APPROVE, "人力资源-薪资发放/合同生效");
        m.put(FINANCE_READ, "财务-查询");
        m.put(FINANCE_WRITE, "财务-收付款开单");
        m.put(FINANCE_APPROVE, "财务-提交/审批/过账核销");
        m.put(EVENT_READ, "业务事件-查询");
        m.put(EVENT_WRITE, "业务事件-订阅/重试管理");
        m.put(REPORT_READ, "报表/看板-查询");
        m.put(AI_USE, "AI 助理-使用");
        m.put(VIEWPREF_USE, "界面视图-个性化");
        m.put(MODULE_MANAGE, "模块注册表-改名/显隐");
        return m;
    }
}
