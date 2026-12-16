package com.aierp.common.idempotency;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记写接口启用幂等保护（任务 B07 / 流程文件 §5 步骤 2.2）。
 *
 * 行为：
 *  - 请求头 X-Idempotency-Key 缺失 → 直接放行（向后兼容，客户端应携带该头）；
 *  - 携带相同 key + 相同参数 → 成功后重放原响应，不重复执行；
 *  - 携带相同 key + 不同参数 → 409 拒绝；
 *  - 相同 key 请求仍在处理中 → 409「处理中」。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {

    /** 业务操作编码，如 finance.receipt.create */
    String operation();
}
