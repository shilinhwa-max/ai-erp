package com.aierp.module.finance.mapper;

import com.aierp.module.finance.entity.FinPayableEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

@Mapper
public interface FinPayableMapper extends BaseMapper<FinPayableEntity> {

    /**
     * 原子核销（应付侧），语义同 FinReceivableMapper.applySettlement（R-03）。
     * 注意：status 的 CASE 必须先于 settled_amount 累加（MySQL SET 左到右求值，见应收侧注释）。
     */
    @Update("UPDATE fin_payable "
            + "SET status = CASE WHEN settled_amount + #{amt} >= amount THEN 'settled' ELSE 'partial' END, "
            + "settled_amount = settled_amount + #{amt}, "
            + "update_time = NOW() "
            + "WHERE id = #{id} AND is_deleted = 0 "
            + "AND status IN ('open','partial') "
            + "AND settled_amount + #{amt} <= amount")
    int applySettlement(@Param("id") Long id, @Param("amt") BigDecimal amt);
}
