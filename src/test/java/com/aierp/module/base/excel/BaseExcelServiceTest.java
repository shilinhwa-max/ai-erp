package com.aierp.module.base.excel;

import com.alibaba.excel.EasyExcel;
import com.aierp.common.exception.BizException;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.entity.SupplierEntity;
import com.aierp.module.base.mapper.CustomerMapper;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.base.service.CustomerService;
import com.aierp.module.base.service.MaterialService;
import com.aierp.module.base.service.SupplierService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 基础资料 Excel 导入导出：Mock 三个 Service 与 Mapper，使用 EasyExcel 生成上传文件。
 */
class BaseExcelServiceTest {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final String[] MATERIAL_HEAD = {
            "编码", "名称", "规格", "单位ID", "分类ID", "售价", "成本价", "状态"};
    private static final String[] SUPPLIER_HEAD = {
            "编码", "名称", "联系人", "电话", "地址", "账期(天)", "状态"};

    private MaterialService materialService;
    private CustomerService customerService;
    private SupplierService supplierService;
    private MaterialMapper materialMapper;
    private CustomerMapper customerMapper;
    private SupplierMapper supplierMapper;
    private BaseExcelService service;

    @BeforeEach
    void setUp() {
        materialService = Mockito.mock(MaterialService.class);
        customerService = Mockito.mock(CustomerService.class);
        supplierService = Mockito.mock(SupplierService.class);
        materialMapper = Mockito.mock(MaterialMapper.class);
        customerMapper = Mockito.mock(CustomerMapper.class);
        supplierMapper = Mockito.mock(SupplierMapper.class);
        service = new BaseExcelService(materialService, customerService, supplierService,
                materialMapper, customerMapper, supplierMapper);
    }

    @Test
    @DisplayName("物料导入：两行合法数据全部保存并返回统计")
    void importMaterialsSavesAllRows() {
        when(materialMapper.selectCount(any())).thenReturn(0L);
        MockMultipartFile file = excel(MATERIAL_HEAD,
                new Object[]{"M001", "螺丝", "M3", "1", "2", "1.50", "0.80", "1"},
                new Object[]{"M002", "螺母", "M3", "", "", "2.00", "1.00", ""});

        Map<String, Object> result = service.importExcel("material", file);

        assertEquals(2, ((Number) result.get("total")).intValue());
        assertEquals(2, ((Number) result.get("success")).intValue());
        assertEquals("material", result.get("type"));

        ArgumentCaptor<MaterialEntity> captor = ArgumentCaptor.forClass(MaterialEntity.class);
        verify(materialService, times(2)).save(captor.capture(), isNull());
        MaterialEntity first = captor.getAllValues().get(0);
        assertEquals("M001", first.getCode());
        assertEquals(Long.valueOf(1L), first.getUnitId());
        assertEquals(Long.valueOf(2L), first.getCategoryId());
        assertEquals(0, first.getPrice().compareTo(new BigDecimal("1.5")));
        assertEquals(Integer.valueOf(1), first.getStatus());
        assertEquals(Integer.valueOf(1), captor.getAllValues().get(1).getStatus());
    }

    @Test
    @DisplayName("物料导入：文件内编码重复时报行号且不写入")
    void importRejectsDuplicateCodeInFile() {
        when(materialMapper.selectCount(any())).thenReturn(0L);
        MockMultipartFile file = excel(MATERIAL_HEAD,
                new Object[]{"M001", "螺丝", "M3", "", "", "1.00", "", "1"},
                new Object[]{"M001", "螺母", "M3", "", "", "2.00", "", "1"});

        BizException error = assertThrows(BizException.class, () -> service.importExcel("material", file));

        assertEquals(400, error.getCode());
        assertTrue(error.getMessage().contains("第 3 行"));
        assertTrue(error.getMessage().contains("重复"));
        verifyNoInteractions(materialService);
    }

    @Test
    @DisplayName("物料导入：库内编码已存在时报行号")
    void importRejectsExistingCodeInDatabase() {
        when(materialMapper.selectCount(any())).thenReturn(1L);
        MockMultipartFile file = excel(MATERIAL_HEAD,
                new Object[]{"M001", "螺丝", "M3", "", "", "1.00", "", "1"});

        BizException error = assertThrows(BizException.class, () -> service.importExcel("material", file));

        assertEquals(400, error.getCode());
        assertTrue(error.getMessage().contains("第 2 行"));
        assertTrue(error.getMessage().contains("已存在"));
        verify(materialService, never()).save(any(MaterialEntity.class), any());
    }

    @Test
    @DisplayName("物料导入：售价不是数字时报行号")
    void importRejectsInvalidPrice() {
        when(materialMapper.selectCount(any())).thenReturn(0L);
        MockMultipartFile file = excel(MATERIAL_HEAD,
                new Object[]{"M001", "螺丝", "M3", "", "", "abc", "", "1"});

        BizException error = assertThrows(BizException.class, () -> service.importExcel("material", file));

        assertEquals(400, error.getCode());
        assertTrue(error.getMessage().contains("第 2 行"));
        assertTrue(error.getMessage().contains("售价"));
        assertTrue(error.getMessage().contains("数字"));
        verifyNoInteractions(materialService);
    }

    @Test
    @DisplayName("供应商导入：账期写入 paymentDays 字段")
    void importSuppliersUsesPaymentDays() {
        when(supplierMapper.selectCount(any())).thenReturn(0L);
        MockMultipartFile file = excel(SUPPLIER_HEAD,
                new Object[]{"S001", "供应商A", "张三", "13800000000", "上海", "30", "1"});

        Map<String, Object> result = service.importExcel("supplier", file);

        assertEquals(1, ((Number) result.get("total")).intValue());
        assertEquals(1, ((Number) result.get("success")).intValue());
        ArgumentCaptor<SupplierEntity> captor = ArgumentCaptor.forClass(SupplierEntity.class);
        verify(supplierService).save(captor.capture(), isNull());
        assertEquals(Integer.valueOf(30), captor.getValue().getPaymentDays());
    }

    @Test
    @DisplayName("未知类型与空文件均返回 400")
    void importRejectsUnknownTypeAndEmptyFile() {
        MockMultipartFile file = excel(MATERIAL_HEAD,
                new Object[]{"M001", "螺丝", "M3", "", "", "1.00", "", "1"});

        BizException unknown = assertThrows(BizException.class,
                () -> service.importExcel("warehouse", file));
        assertEquals(400, unknown.getCode());
        assertTrue(unknown.getMessage().contains("未知类型"));

        MockMultipartFile empty = new MockMultipartFile("file", "empty.xlsx", XLSX_CONTENT_TYPE, new byte[0]);
        BizException emptyError = assertThrows(BizException.class,
                () -> service.importExcel("material", empty));
        assertEquals(400, emptyError.getCode());
        assertTrue(emptyError.getMessage().contains("Excel"));
    }

    @Test
    @DisplayName("物料导出：表头与数据一一对应")
    void exportMaterials() {
        MaterialEntity entity = new MaterialEntity();
        entity.setCode("M001");
        entity.setName("螺丝");
        entity.setSpec("M3");
        entity.setUnitId(1L);
        entity.setCategoryId(2L);
        entity.setPrice(new BigDecimal("1.5"));
        entity.setCostPrice(new BigDecimal("0.8"));
        entity.setStatus(1);
        when(materialMapper.selectList(any())).thenReturn(List.of(entity));

        List<Map<Integer, String>> sheet = read(service.export("material"));

        assertEquals(2, sheet.size());
        assertEquals("编码", sheet.get(0).get(0));
        assertEquals("成本价", sheet.get(0).get(6));
        assertEquals("M001", sheet.get(1).get(0));
        assertEquals("螺丝", sheet.get(1).get(1));
        assertEquals(0, new BigDecimal(sheet.get(1).get(3)).compareTo(BigDecimal.ONE));
        assertEquals(0, new BigDecimal(sheet.get(1).get(7)).compareTo(BigDecimal.ONE));
    }

    private MockMultipartFile excel(String[] head, Object[]... rows) {
        List<List<String>> headList = new ArrayList<>();
        for (String item : head) {
            headList.add(List.of(item));
        }
        List<List<Object>> data = new ArrayList<>();
        for (Object[] row : rows) {
            data.add(Arrays.asList(row));
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        EasyExcel.write(output).head(headList).sheet("数据").doWrite(data);
        return new MockMultipartFile("file", "import.xlsx", XLSX_CONTENT_TYPE, output.toByteArray());
    }

    private List<Map<Integer, String>> read(byte[] bytes) {
        return EasyExcel.read(new ByteArrayInputStream(bytes)).headRowNumber(0).sheet().doReadSync();
    }
}
