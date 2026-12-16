package com.aierp.module.mfg;

import com.aierp.common.doc.DocNoGenerator;
import com.aierp.common.doc.EventPublisher;
import com.aierp.common.exception.BizException;
import com.aierp.module.mfg.dto.BomSaveReq;
import com.aierp.module.mfg.entity.MfgBomEntity;
import com.aierp.module.mfg.entity.MfgBomItemEntity;
import com.aierp.module.mfg.mapper.MfgBomItemMapper;
import com.aierp.module.mfg.mapper.MfgBomMapper;
import com.aierp.module.mfg.service.BomService;
import com.aierp.module.system.service.CustomFieldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** BOM：子件校验、单一生效版本、多层展开与循环检测 */
class BomServiceTest {

    private MfgBomMapper bomMapper;
    private MfgBomItemMapper itemMapper;
    private BomService service;

    @BeforeEach
    void setUp() {
        bomMapper = Mockito.mock(MfgBomMapper.class);
        itemMapper = Mockito.mock(MfgBomItemMapper.class);
        DocNoGenerator docNoGenerator = Mockito.mock(DocNoGenerator.class);
        EventPublisher eventPublisher = Mockito.mock(EventPublisher.class);
        CustomFieldService customFieldService = Mockito.mock(CustomFieldService.class);
        when(docNoGenerator.next("BM")).thenReturn("BM-20261019-0001");
        when(customFieldService.validateAndNormalizeExt(eq("mfg_bom"), any())).thenReturn(Map.of());
        when(customFieldService.serializeExt(any())).thenReturn("{}");
        service = new BomService(bomMapper, itemMapper, docNoGenerator, eventPublisher, customFieldService);
    }

    private BomSaveReq req(Long materialId, BomSaveReq.Item... items) {
        BomSaveReq req = new BomSaveReq();
        req.setMaterialId(materialId);
        req.setItems(List.of(items));
        return req;
    }

    private BomSaveReq.Item item(Long componentId, String qtyPer, String loss) {
        BomSaveReq.Item it = new BomSaveReq.Item();
        it.setComponentId(componentId);
        it.setQtyPer(new BigDecimal(qtyPer));
        it.setLossRate(new BigDecimal(loss));
        return it;
    }

    @Test
    @DisplayName("子件与成品相同 → 400")
    void selfReferenceRejected() {
        BizException e = assertThrows(BizException.class,
                () -> service.create(req(1L, item(1L, "1", "0"))));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("自身引用"));
        verify(bomMapper, never()).insert(any(MfgBomEntity.class));
    }

    @Test
    @DisplayName("同一子件重复出现 → 400")
    void duplicateComponentRejected() {
        BizException e = assertThrows(BizException.class,
                () -> service.create(req(1L, item(2L, "1", "0"), item(2L, "2", "0"))));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("重复"));
    }

    @Test
    @DisplayName("创建：写表头与子件，返回 id")
    void createWritesHeaderAndItems() {
        when(bomMapper.insert(any(MfgBomEntity.class))).thenAnswer(inv -> {
            inv.getArgument(0, MfgBomEntity.class).setId(9L);
            return 1;
        });
        Long id = service.create(req(1L, item(2L, "2", "5"), item(3L, "1", "0")));
        assertEquals(9L, id);
        verify(itemMapper, Mockito.times(2)).insert(any(MfgBomItemEntity.class));
    }

    @Test
    @DisplayName("启用新版本：同成品其它已启用版本自动停用")
    void enableDisablesOtherVersion() {
        MfgBomEntity target = new MfgBomEntity();
        target.setId(5L);
        target.setMaterialId(1L);
        target.setStatus("draft");
        target.setBomNo("BM-1");
        when(bomMapper.selectById(5L)).thenReturn(target);
        when(itemMapper.selectList(any())).thenReturn(List.of(new MfgBomItemEntity()));

        MfgBomEntity old = new MfgBomEntity();
        old.setId(4L);
        old.setMaterialId(1L);
        old.setStatus("enabled");
        when(bomMapper.selectList(any())).thenReturn(List.of(old));

        service.enable(5L);

        assertEquals("disabled", old.getStatus());
        assertEquals("enabled", target.getStatus());
        verify(bomMapper, Mockito.times(2)).updateById(any(MfgBomEntity.class));
    }

    @Test
    @DisplayName("多层展开：用量按基准产出与损耗率换算")
    void explodeMultiLevel() {
        MfgBomEntity fgBom = new MfgBomEntity();
        fgBom.setId(100L);
        fgBom.setMaterialId(1L);
        fgBom.setBaseQty(new BigDecimal("2"));
        fgBom.setStatus("enabled");
        MfgBomEntity subBom = new MfgBomEntity();
        subBom.setId(200L);
        subBom.setMaterialId(2L);
        subBom.setBaseQty(BigDecimal.ONE);
        subBom.setStatus("enabled");

        when(bomMapper.selectOne(any())).thenReturn(fgBom, subBom, null, null);

        MfgBomItemEntity sub = new MfgBomItemEntity();
        sub.setBomId(100L);
        sub.setComponentId(2L);
        sub.setQtyPer(new BigDecimal("3"));
        sub.setLossRate(new BigDecimal("10"));
        MfgBomItemEntity raw = new MfgBomItemEntity();
        raw.setBomId(200L);
        raw.setComponentId(3L);
        raw.setQtyPer(new BigDecimal("4"));
        raw.setLossRate(BigDecimal.ZERO);

        when(itemMapper.selectList(any())).thenReturn(List.of(sub), List.of(raw));

        // 10 个成品：10/2*3*1.1 = 16.5 个子件 → 16.5*4 = 66 个末级物料
        List<BomService.ExplodeRow> rows = service.explode(1L, new BigDecimal("10"));
        assertEquals(1, rows.size());
        assertEquals(3L, rows.get(0).materialId());
        assertEquals(0, new BigDecimal("66").compareTo(rows.get(0).qty()));
        assertEquals(3, rows.get(0).level());
    }

    @Test
    @DisplayName("循环引用 → 400")
    void cycleDetected() {
        MfgBomEntity bomA = new MfgBomEntity();
        bomA.setId(1L);
        bomA.setMaterialId(1L);
        bomA.setBaseQty(BigDecimal.ONE);
        MfgBomItemEntity toB = new MfgBomItemEntity();
        toB.setComponentId(2L);
        toB.setQtyPer(BigDecimal.ONE);
        toB.setLossRate(BigDecimal.ZERO);
        MfgBomEntity bomB = new MfgBomEntity();
        bomB.setId(2L);
        bomB.setMaterialId(2L);
        bomB.setBaseQty(BigDecimal.ONE);
        MfgBomItemEntity toA = new MfgBomItemEntity();
        toA.setComponentId(1L);
        toA.setQtyPer(BigDecimal.ONE);
        toA.setLossRate(BigDecimal.ZERO);

        when(bomMapper.selectOne(any())).thenReturn(bomA, bomB);
        when(itemMapper.selectList(any())).thenReturn(List.of(toB), List.of(toA));

        BizException e = assertThrows(BizException.class, () -> service.explode(1L, BigDecimal.ONE));
        assertEquals(400, e.getCode());
        assertTrue(e.getMessage().contains("循环"));
    }
}
