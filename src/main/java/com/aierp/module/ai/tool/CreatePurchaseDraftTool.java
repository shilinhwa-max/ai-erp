package com.aierp.module.ai.tool;

import com.aierp.common.exception.BizException;
import com.aierp.module.ai.entity.AiTaskEntity;
import com.aierp.module.ai.mapper.AiTaskMapper;
import com.aierp.module.base.entity.SupplierEntity;
import com.aierp.module.base.entity.WarehouseEntity;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.base.mapper.WarehouseMapper;
import com.aierp.module.purchase.dto.PurOrderSaveReq;
import com.aierp.module.purchase.entity.PurOrderEntity;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import com.aierp.module.purchase.service.PurchaseService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;

/**
 * create_purchase_draft（R2 草稿写入）：生成采购订单草稿。
 * AI 永远不能把单据推过 approved——本工具产物固定 draft，人工确认才 submitted。
 * 幂等：同参数（conversation+material+qty+supplier）重复调用返回原草稿。
 */
@Component
public class CreatePurchaseDraftTool implements ToolHandler {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final PurchaseService purchaseService;
    private final AiTaskMapper taskMapper;
    private final PurOrderMapper orderMapper;
    private final SupplierMapper supplierMapper;
    private final WarehouseMapper warehouseMapper;
    private final MaterialMapper materialMapper;

    public CreatePurchaseDraftTool(PurchaseService purchaseService, AiTaskMapper taskMapper,
                                   PurOrderMapper orderMapper, SupplierMapper supplierMapper,
                                   WarehouseMapper warehouseMapper, MaterialMapper materialMapper) {
        this.purchaseService = purchaseService;
        this.taskMapper = taskMapper;
        this.orderMapper = orderMapper;
        this.supplierMapper = supplierMapper;
        this.warehouseMapper = warehouseMapper;
        this.materialMapper = materialMapper;
    }

    @Override
    public ToolSpec spec() {
        return ToolSpec.draft("create_purchase_draft",
                "生成采购订单草稿（draft，需人工确认后才会提交审核）。materialId/qty 必填；"
                        + "supplierId/warehouseId 可选（缺省取第一个启用的）；price 可选（缺省用物料参考成本）。",
                """
                {
                  "type": "object",
                  "properties": {
                    "materialId": {"type": "integer"},
                    "qty": {"type": "number"},
                    "price": {"type": "number"},
                    "supplierId": {"type": "integer"},
                    "warehouseId": {"type": "integer"},
                    "reason": {"type": "string"}
                  },
                  "required": ["materialId", "qty"]
                }
                """,
                """
                {
                  "type": "object",
                  "properties": {
                    "orderId": {"type": "integer"},
                    "docNo": {"type": "string"},
                    "status": {"type": "string"},
                    "taskId": {"type": "integer"}
                  },
                  "required": ["orderId", "docNo", "status"]
                }
                """,
                java.util.List.of("purchase:write"));
    }

    @Override
    public ToolResult execute(JsonNode args, ToolContext context) {
        long materialId = args.path("materialId").asLong(0);
        BigDecimal qty = new BigDecimal(args.path("qty").asText("0"));
        if (materialId <= 0 || qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(400, "materialId/qty 无效");
        }
        BigDecimal price = args.path("price").isMissingNode() || args.path("price").isNull()
                ? null : new BigDecimal(args.path("price").asText());
        Long supplierId = args.path("supplierId").isMissingNode() || args.path("supplierId").isNull()
                ? null : args.path("supplierId").asLong();
        Long warehouseId = args.path("warehouseId").isMissingNode() || args.path("warehouseId").isNull()
                ? null : args.path("warehouseId").asLong();
        String reason = args.path("reason").asText("");

        if (supplierId == null) {
            List<SupplierEntity> sups = supplierMapper.selectList(new LambdaQueryWrapper<SupplierEntity>()
                    .eq(SupplierEntity::getStatus, 1).last("LIMIT 1"));
            if (sups.isEmpty()) {
                throw new BizException(400, "无可用供应商，请提供 supplierId");
            }
            supplierId = sups.get(0).getId();
        }
        if (warehouseId == null) {
            List<WarehouseEntity> whs = warehouseMapper.selectList(new LambdaQueryWrapper<WarehouseEntity>()
                    .eq(WarehouseEntity::getStatus, 1).last("LIMIT 1"));
            if (whs.isEmpty()) {
                throw new BizException(400, "无可用仓库，请提供 warehouseId");
            }
            warehouseId = whs.get(0).getId();
        }

        String idemKey = "cpd:" + context.conversationId() + ":" + sha(materialId + "|" + qty + "|" + supplierId);
        AiTaskEntity existing = taskMapper.selectOne(new LambdaQueryWrapper<AiTaskEntity>()
                .eq(AiTaskEntity::getIdempotencyKey, idemKey));
        if (existing != null && existing.getResultDoc() != null) {
            return new ToolResult(existing.getResultDoc(), buildEvidence("幂等命中，返回原草稿"));
        }

        if (price == null) {
            var mat = materialMapper.selectById(materialId);
            if (mat == null) {
                throw new BizException(404, "物料不存在: " + materialId);
            }
            price = mat.getCostPrice();
        }
        PurOrderSaveReq req = new PurOrderSaveReq();
        req.setSupplierId(supplierId);
        req.setWarehouseId(warehouseId);
        PurOrderSaveReq.Item item = new PurOrderSaveReq.Item();
        item.setMaterialId(materialId);
        item.setQty(qty);
        item.setPrice(price == null ? BigDecimal.ZERO : price);
        item.setRemark(reason);
        req.setItems(List.of(item));

        Long orderId = purchaseService.createOrder(req);
        PurOrderEntity order = orderMapper.selectById(orderId);

        ObjectNode data = MAPPER.createObjectNode();
        data.put("orderId", orderId);
        data.put("docNo", order.getDocNo());
        data.put("status", order.getStatus());
        data.put("supplierId", supplierId);
        data.put("warehouseId", warehouseId);
        data.put("materialId", materialId);
        data.put("qty", qty);
        data.put("reason", reason);
        String dataJson = data.toString();

        AiTaskEntity task = new AiTaskEntity();
        task.setConversationId(context.conversationId());
        task.setToolName("create_purchase_draft");
        task.setParams(args.toString());
        task.setResultDoc(dataJson);
        task.setStatus("draft");
        task.setIdempotencyKey(idemKey);
        task.setCreatedBy(context.userId());
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.insert(task);
        // taskId 追加进 resultDoc 并回写：幂等命中时也能返回完整 taskId（E07 验收依赖）
        data.put("taskId", task.getId());
        dataJson = data.toString();
        task.setResultDoc(dataJson);
        taskMapper.updateById(task);

        return new ToolResult(dataJson, buildEvidence("草稿采购订单已生成，等待人工确认"));
    }

    private String buildEvidence(String calc) {
        try {
            ObjectNode evidence = MAPPER.createObjectNode();
            evidence.put("calc", calc);
            evidence.put("confidence", "high");
            evidence.putArray("sources").addObject()
                    .put("table", "pur_order+ai_task").put("rows", 1)
                    .put("asOf", LocalDateTime.now().toString());
            return evidence.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String sha(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                sb.append(String.format("%02x", h[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
