package com.aierp.module.base.excel;

import com.alibaba.excel.EasyExcel;
import com.aierp.common.exception.BizException;
import com.aierp.module.base.entity.CustomerEntity;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.entity.SupplierEntity;
import com.aierp.module.base.mapper.CustomerMapper;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.base.service.CustomerService;
import com.aierp.module.base.service.MaterialService;
import com.aierp.module.base.service.SupplierService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 基础资料 Excel 导入导出：物料 / 客户 / 供应商。
 * 导入按列索引读取，校验全部通过后在同一个事务内写入。
 */
@Service
public class BaseExcelService {

    public static final String TYPE_MATERIAL = "material";
    public static final String TYPE_CUSTOMER = "customer";
    public static final String TYPE_SUPPLIER = "supplier";

    private static final int MAX_EXPORT_ROWS = 5000;
    private static final int MAX_ERROR_DISPLAY = 10;

    private final MaterialService materialService;
    private final CustomerService customerService;
    private final SupplierService supplierService;
    private final MaterialMapper materialMapper;
    private final CustomerMapper customerMapper;
    private final SupplierMapper supplierMapper;

    public BaseExcelService(MaterialService materialService, CustomerService customerService,
                            SupplierService supplierService, MaterialMapper materialMapper,
                            CustomerMapper customerMapper, SupplierMapper supplierMapper) {
        this.materialService = materialService;
        this.customerService = customerService;
        this.supplierService = supplierService;
        this.materialMapper = materialMapper;
        this.customerMapper = customerMapper;
        this.supplierMapper = supplierMapper;
    }

    /**
     * 导出基础资料，最多 5000 行。
     */
    public byte[] export(String type) {
        String normalized = normalizeType(type);
        return switch (normalized) {
            case TYPE_MATERIAL -> exportMaterials();
            case TYPE_CUSTOMER -> exportCustomers();
            default -> exportSuppliers();
        };
    }

    /**
     * 原子导入基础资料：任一行校验失败都不写入。
     */
    @Transactional
    public Map<String, Object> importExcel(String type, MultipartFile file) {
        String normalized = normalizeType(type);
        List<Map<Integer, String>> rows = readRows(file);
        int success = switch (normalized) {
            case TYPE_MATERIAL -> importMaterials(rows);
            case TYPE_CUSTOMER -> importCustomers(rows);
            default -> importSuppliers(rows);
        };
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", rows.size());
        result.put("success", success);
        result.put("type", normalized);
        return result;
    }

    /* ---------- 导出 ---------- */

    private byte[] exportMaterials() {
        List<MaterialEntity> list = materialMapper.selectList(new LambdaQueryWrapper<MaterialEntity>()
                .orderByAsc(MaterialEntity::getCode)
                .last("LIMIT " + MAX_EXPORT_ROWS));
        List<List<String>> head = List.of(
                List.of("编码"),
                List.of("名称"),
                List.of("规格"),
                List.of("单位ID"),
                List.of("分类ID"),
                List.of("售价"),
                List.of("成本价"),
                List.of("状态"));
        List<List<Object>> data = new ArrayList<>();
        for (MaterialEntity entity : list) {
            data.add(List.of(
                    text(entity.getCode()),
                    text(entity.getName()),
                    text(entity.getSpec()),
                    value(entity.getUnitId()),
                    value(entity.getCategoryId()),
                    value(entity.getPrice()),
                    value(entity.getCostPrice()),
                    value(entity.getStatus())));
        }
        return write("物料", head, data);
    }

    private byte[] exportCustomers() {
        List<CustomerEntity> list = customerMapper.selectList(new LambdaQueryWrapper<CustomerEntity>()
                .orderByAsc(CustomerEntity::getCode)
                .last("LIMIT " + MAX_EXPORT_ROWS));
        List<List<String>> head = List.of(
                List.of("编码"),
                List.of("名称"),
                List.of("联系人"),
                List.of("电话"),
                List.of("地址"),
                List.of("账期(天)"),
                List.of("状态"));
        List<List<Object>> data = new ArrayList<>();
        for (CustomerEntity entity : list) {
            data.add(List.of(
                    text(entity.getCode()),
                    text(entity.getName()),
                    text(entity.getContact()),
                    text(entity.getPhone()),
                    text(entity.getAddress()),
                    value(entity.getCreditDays()),
                    value(entity.getStatus())));
        }
        return write("客户", head, data);
    }

    private byte[] exportSuppliers() {
        List<SupplierEntity> list = supplierMapper.selectList(new LambdaQueryWrapper<SupplierEntity>()
                .orderByAsc(SupplierEntity::getCode)
                .last("LIMIT " + MAX_EXPORT_ROWS));
        List<List<String>> head = List.of(
                List.of("编码"),
                List.of("名称"),
                List.of("联系人"),
                List.of("电话"),
                List.of("地址"),
                List.of("账期(天)"),
                List.of("状态"));
        List<List<Object>> data = new ArrayList<>();
        for (SupplierEntity entity : list) {
            data.add(List.of(
                    text(entity.getCode()),
                    text(entity.getName()),
                    text(entity.getContact()),
                    text(entity.getPhone()),
                    text(entity.getAddress()),
                    value(entity.getPaymentDays()),
                    value(entity.getStatus())));
        }
        return write("供应商", head, data);
    }

    /* ---------- 导入 ---------- */

    private int importMaterials(List<Map<Integer, String>> rows) {
        List<MaterialExcelRow> parsed = new ArrayList<>();
        List<Integer> rowNos = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            int rowNo = i + 2;
            Map<Integer, String> raw = rows.get(i);
            MaterialExcelRow row = new MaterialExcelRow();
            String code = cell(raw, 0);
            String name = cell(raw, 1);
            row.setCode(code);
            row.setName(name);
            validateCode(code, rowNo, codes, errors, materialMapper, MaterialEntity::getCode);
            if (name.isEmpty()) {
                errors.add("第 " + rowNo + " 行：名称不能为空");
            }
            row.setSpec(cell(raw, 2));
            row.setUnitId(parseLong(cell(raw, 3), "单位ID", rowNo, errors));
            row.setCategoryId(parseLong(cell(raw, 4), "分类ID", rowNo, errors));
            row.setPrice(parseDecimal(cell(raw, 5), "售价", rowNo, errors));
            row.setCostPrice(parseDecimal(cell(raw, 6), "成本价", rowNo, errors));
            row.setStatus(parseStatus(cell(raw, 7), rowNo, errors));
            parsed.add(row);
            rowNos.add(rowNo);
        }
        if (!errors.isEmpty()) {
            throw validationError(errors);
        }
        int success = 0;
        for (int i = 0; i < parsed.size(); i++) {
            try {
                materialService.save(parsed.get(i).toEntity(), null);
                success++;
            } catch (BizException e) {
                throw new BizException(e.getCode(), "第 " + rowNos.get(i) + " 行：" + e.getMessage());
            }
        }
        return success;
    }

    private int importCustomers(List<Map<Integer, String>> rows) {
        List<CustomerExcelRow> parsed = new ArrayList<>();
        List<Integer> rowNos = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            int rowNo = i + 2;
            Map<Integer, String> raw = rows.get(i);
            CustomerExcelRow row = new CustomerExcelRow();
            String code = cell(raw, 0);
            String name = cell(raw, 1);
            row.setCode(code);
            row.setName(name);
            validateCode(code, rowNo, codes, errors, customerMapper, CustomerEntity::getCode);
            if (name.isEmpty()) {
                errors.add("第 " + rowNo + " 行：名称不能为空");
            }
            row.setContact(cell(raw, 2));
            row.setPhone(cell(raw, 3));
            row.setAddress(cell(raw, 4));
            row.setCreditDays(parseInteger(cell(raw, 5), "账期", rowNo, errors));
            row.setStatus(parseStatus(cell(raw, 6), rowNo, errors));
            parsed.add(row);
            rowNos.add(rowNo);
        }
        if (!errors.isEmpty()) {
            throw validationError(errors);
        }
        int success = 0;
        for (int i = 0; i < parsed.size(); i++) {
            try {
                customerService.save(parsed.get(i).toEntity(), null);
                success++;
            } catch (BizException e) {
                throw new BizException(e.getCode(), "第 " + rowNos.get(i) + " 行：" + e.getMessage());
            }
        }
        return success;
    }

    private int importSuppliers(List<Map<Integer, String>> rows) {
        List<SupplierExcelRow> parsed = new ArrayList<>();
        List<Integer> rowNos = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            int rowNo = i + 2;
            Map<Integer, String> raw = rows.get(i);
            SupplierExcelRow row = new SupplierExcelRow();
            String code = cell(raw, 0);
            String name = cell(raw, 1);
            row.setCode(code);
            row.setName(name);
            validateCode(code, rowNo, codes, errors, supplierMapper, SupplierEntity::getCode);
            if (name.isEmpty()) {
                errors.add("第 " + rowNo + " 行：名称不能为空");
            }
            row.setContact(cell(raw, 2));
            row.setPhone(cell(raw, 3));
            row.setAddress(cell(raw, 4));
            row.setPaymentDays(parseInteger(cell(raw, 5), "账期", rowNo, errors));
            row.setStatus(parseStatus(cell(raw, 6), rowNo, errors));
            parsed.add(row);
            rowNos.add(rowNo);
        }
        if (!errors.isEmpty()) {
            throw validationError(errors);
        }
        int success = 0;
        for (int i = 0; i < parsed.size(); i++) {
            try {
                supplierService.save(parsed.get(i).toEntity(), null);
                success++;
            } catch (BizException e) {
                throw new BizException(e.getCode(), "第 " + rowNos.get(i) + " 行：" + e.getMessage());
            }
        }
        return success;
    }

    /* ---------- 读取与校验 ---------- */

    private List<Map<Integer, String>> readRows(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(400, "请选择要导入的 Excel 文件");
        }
        try (InputStream input = file.getInputStream()) {
            List<Map<Integer, String>> rows = EasyExcel.read(input)
                    .headRowNumber(1)
                    .sheet()
                    .doReadSync();
            if (rows == null || rows.isEmpty()) {
                throw new BizException(400, "Excel 中没有可导入的数据");
            }
            return rows;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(400, "Excel 解析失败：" + e.getMessage());
        }
    }

    private <T> void validateCode(String code, int rowNo, Set<String> fileCodes, List<String> errors,
                                  BaseMapper<T> mapper, SFunction<T, String> codeColumn) {
        if (code.isEmpty()) {
            errors.add("第 " + rowNo + " 行：编码不能为空");
            return;
        }
        if (!fileCodes.add(code)) {
            errors.add("第 " + rowNo + " 行：编码在文件内重复：" + code);
            return;
        }
        Long count = mapper.selectCount(new LambdaQueryWrapper<T>().eq(codeColumn, code));
        if (count != null && count > 0) {
            errors.add("第 " + rowNo + " 行：编码已存在：" + code);
        }
    }

    private Long parseLong(String raw, String label, int rowNo, List<String> errors) {
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException e) {
            errors.add("第 " + rowNo + " 行：" + label + "必须为整数");
            return null;
        }
    }

    private Integer parseInteger(String raw, String label, int rowNo, List<String> errors) {
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(raw);
        } catch (NumberFormatException e) {
            errors.add("第 " + rowNo + " 行：" + label + "必须为整数");
            return null;
        }
    }

    private BigDecimal parseDecimal(String raw, String label, int rowNo, List<String> errors) {
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(raw);
        } catch (NumberFormatException e) {
            errors.add("第 " + rowNo + " 行：" + label + "必须为数字");
            return null;
        }
    }

    private Integer parseStatus(String raw, int rowNo, List<String> errors) {
        if (raw.isEmpty()) {
            return 1;
        }
        if (!"0".equals(raw) && !"1".equals(raw)) {
            errors.add("第 " + rowNo + " 行：状态只能为 0 或 1");
            return null;
        }
        return Integer.valueOf(raw);
    }

    private BizException validationError(List<String> errors) {
        String message = String.join("；", errors.stream().limit(MAX_ERROR_DISPLAY).toList());
        if (errors.size() > MAX_ERROR_DISPLAY) {
            message = message + "……";
        }
        return new BizException(400, message + "（共 " + errors.size() + " 处错误，最多展示 "
                + MAX_ERROR_DISPLAY + " 条）");
    }

    /* ---------- 通用 ---------- */

    private String normalizeType(String type) {
        String normalized = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case TYPE_MATERIAL, TYPE_CUSTOMER, TYPE_SUPPLIER -> normalized;
            default -> throw new BizException(400,
                    "未知类型: " + type + "，可用: material/customer/supplier");
        };
    }

    private String cell(Map<Integer, String> row, int index) {
        String value = row.get(index);
        return value == null ? "" : value.trim();
    }

    private byte[] write(String sheetName, List<List<String>> head, List<List<Object>> data) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        EasyExcel.write(output).head(head).sheet(sheetName).doWrite(data);
        return output.toByteArray();
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private Object value(Object value) {
        return value == null ? "" : value;
    }
}
