package com.aierp.module.base.excel;

import com.aierp.module.base.entity.SupplierEntity;
import lombok.Data;

/**
 * 供应商 Excel 行：编码、名称、联系人、电话、地址、账期、状态。
 */
@Data
public class SupplierExcelRow {

    private String code;
    private String name;
    private String contact;
    private String phone;
    private String address;
    private Integer paymentDays;
    private Integer status;

    public SupplierEntity toEntity() {
        SupplierEntity entity = new SupplierEntity();
        entity.setCode(code);
        entity.setName(name);
        entity.setContact(contact);
        entity.setPhone(phone);
        entity.setAddress(address);
        entity.setPaymentDays(paymentDays);
        entity.setStatus(status);
        return entity;
    }
}
