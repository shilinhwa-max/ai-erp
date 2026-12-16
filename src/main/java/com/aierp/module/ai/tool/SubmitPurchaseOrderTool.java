package com.aierp.module.ai.tool;

import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.exception.BizException;
import com.aierp.module.purchase.entity.PurOrderEntity;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import com.aierp.module.purchase.service.PurchaseService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * submit_purchase_order（R3 审批写入）：把已存在的采购草稿提交审核。
 * 安全边界：AI 只能"发起"，调用永远进入人工确认队列（Agent 授权不可放开 R3），
 * 人工确认后才由确认人身份执行 draft → submitted；AI 不能直接过 approved。
 */
@Component
public class SubmitPurchaseOrderTool implements ToolHandler {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final PurchaseService purchaseService;
    private final PurOrderMapper orderMapper;

    public SubmitPurchaseOrderTool(PurchaseService purchaseService, PurOrderMapper orderMapper) {
        this.purchaseService = purchaseService;
        this.orderMapper = orderMapper;
    }

    @Override
    public ToolSpec spec() {
        return ToolSpec.writeWithApproval("submit_purchase_order",
                "提交已存在的采购草稿单进入审核（R3：必须人工确认，AI 无法自动执行）。"
                        + "orderId 必填（可用 create_purchase_draft 先建草稿）。",
                """
                {
                  "type": "object",
                  "properties": {
                    "orderId": {"type": "integer"},
                    "reason": {"type": "string"}
                  },
                  "required": ["orderId"]
                }
                """,
                """
                {
                  "type": "object",
                  "properties": {
                    "orderId": {"type": "integer"},
                    "docNo": {"type": "string"},
                    "newStatus": {"type": "string"}
                  },
                  "required": ["orderId", "newStatus"]
                }
                """,
                java.util.List.of("purchase:write"));
    }

    @Override
    public ToolResult execute(JsonNode args, ToolContext context) {
        long orderId = args.path("orderId").asLong(0);
        if (orderId <= 0) {
            throw new BizException(400, "orderId 无效");
        }
        PurOrderEntity order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException(404, "采购订单不存在: " + orderId);
        }
        if (!DocStateMachine.DRAFT.equals(order.getStatus())) {
            throw new BizException(409, "仅 draft 状态可提交，当前: " + order.getStatus());
        }
        purchaseService.transition(orderId, DocStateMachine.SUBMITTED, context.userId());
        String reason = args.path("reason").asText("");
        ObjectNode data = MAPPER.createObjectNode();
        data.put("orderId", orderId);
        data.put("docNo", order.getDocNo());
        data.put("newStatus", DocStateMachine.SUBMITTED);
        data.put("reason", reason);
        return new ToolResult(data.toString(), buildEvidence());
    }

    private String buildEvidence() {
        try {
            ObjectNode evidence = MAPPER.createObjectNode();
            evidence.put("calc", "人工确认后执行提交（R3）：draft → submitted，AI 不可自动触发");
            evidence.put("confidence", "high");
            evidence.putArray("sources").addObject()
                    .put("table", "pur_order+ai_agent_action").put("rows", 1)
                    .put("asOf", LocalDateTime.now().toString());
            return evidence.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
