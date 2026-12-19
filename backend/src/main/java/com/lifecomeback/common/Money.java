package com.lifecomeback.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 货币工具：统一 2 位小数、四舍五入，保证账本可精确对账。 */
public final class Money {
    public static final int SCALE = 2;
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

    private Money() {}

    public static BigDecimal of(String v) {
        return new BigDecimal(v).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal of(double v) {
        return BigDecimal.valueOf(v).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal scale(BigDecimal v) {
        return v == null ? ZERO : v.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static boolean isPositive(BigDecimal v) {
        return v != null && v.compareTo(BigDecimal.ZERO) > 0;
    }

    public static boolean isNegative(BigDecimal v) {
        return v != null && v.compareTo(BigDecimal.ZERO) < 0;
    }
}