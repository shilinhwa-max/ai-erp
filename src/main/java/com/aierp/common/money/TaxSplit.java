package com.aierp.common.money;

import com.aierp.common.exception.BizException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 价税分离：含税总额 + 税率% → [不含税金额, 税额]（均为 2 位小数，net+tax=总额）。
 */
public final class TaxSplit {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private TaxSplit() {
    }

    public static BigDecimal[] split(BigDecimal totalInclTax, BigDecimal ratePercent) {
        BigDecimal total = totalInclTax == null ? BigDecimal.ZERO : totalInclTax;
        BigDecimal rate = ratePercent == null ? BigDecimal.ZERO : ratePercent;
        if (rate.signum() < 0 || rate.compareTo(HUNDRED) > 0) {
            throw new BizException(400, "税率需在 0-100 之间");
        }
        BigDecimal total2 = total.setScale(2, RoundingMode.HALF_UP);
        BigDecimal net = rate.signum() == 0
                ? total2
                : total2.multiply(HUNDRED).divide(HUNDRED.add(rate), 2, RoundingMode.HALF_UP);
        return new BigDecimal[]{net, total2.subtract(net)};
    }
}
