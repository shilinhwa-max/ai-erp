package com.aierp.module.finance.mapper;

import com.aierp.module.finance.entity.FinReceivableEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

@Mapper
public interface FinReceivableMapper extends BaseMapper<FinReceivableEntity> {

    /**
     * 原子核销：在数据库侧完成「累加 + 状态判定 + 超额拦截」，
     * 避免读后写竞态导致的超额核销（R-03 / 流程文件 §4 步骤 1.4）。
     * 返回 0 表示状态不允许核销（已 settled/closed/已删除）或累加后超出金额，
     * 两种情况都由调用方转换为业务错误。
     * 注意：MySQL 单表 UPDATE 的 SET 子句从左到右求值，后续表达式会看到前面赋值后的新值，
     * 因此 status 的 CASE 必须放在 settled_amount 累加之前，基于核销前的余额判定；
     * WHERE 子句始终基于旧值，不受影响。
     */
    @Update("UPDATE fin_receivable "
            + "SET status = CASE WHEN settled_amount + #{amt} >= amount THEN 'settled' ELSE 'partial' END, "
            + "settled_amount = settled_amount + #{amt}, "
            + "update_time = NOW() "
            + "WHERE id = #{id} AND is_deleted = 0 "
            + "AND status IN ('open','partial') "
            + "AND settled_amount + #{amt} <= amount")
    int applySettlement(@Param("id") Long id, @Param("amt") BigDecimal amt);
}
