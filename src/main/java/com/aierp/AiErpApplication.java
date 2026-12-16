package com.aierp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan({
        "com.aierp.module.system.mapper",
        "com.aierp.module.base.mapper",
        "com.aierp.module.purchase.mapper",
        "com.aierp.module.sale.mapper",
        "com.aierp.module.inventory.mapper",
        "com.aierp.module.event.mapper",
        "com.aierp.module.finance.mapper",
        "com.aierp.module.ai.mapper",
        "com.aierp.module.mfg.mapper",
        "com.aierp.module.quality.mapper",
        "com.aierp.module.crm.mapper",
        "com.aierp.module.hr.mapper",
        "com.aierp.module.approval.mapper",
        "com.aierp.module.print.mapper",
        "com.aierp.common.idempotency"})
public class AiErpApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiErpApplication.class, args);
    }
}
