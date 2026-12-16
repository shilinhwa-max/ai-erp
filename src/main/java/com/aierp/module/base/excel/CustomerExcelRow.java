package com.aierp.module.base.excel;

import com.aierp.module.base.entity.CustomerEntity;
import lombok.Data;

/**
 * 客户 Excel 行：编码、名称、联系人、电话、地址、账期、状态。
 */
@Data
public class CustomerExcelRow {

    private String code;
    private String name;
    private String contact;
    private String phone;
    private String address;
    private Integer creditDays;
    private Integer status;

    public CustomerEntity toEntity() {
        CustomerEntity entity = new CustomerEntity();
        entity.setCode(code);
        entity.setName(name);
        entity.setContact(contact);
        entity.setPhone(phone);
        entity.setAddress(address);
        entity.setCreditDays(creditDays);
        entity.setStatus(status);
        return entity;
    }
}
