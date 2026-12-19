package com.lifecomeback.economy;

import java.math.BigDecimal;
import java.util.List;

/** 财富分布指标：基尼系数、最高收入占比等，用于动态税率与救助判定。 */
public final class WealthMetrics {

    private WealthMetrics() {}

    /** 基尼系数（0 = 完全平等，1 = 完全不平等） */
    public static BigDecimal gini(List<BigDecimal> wealth) {
        int n = wealth.size();
        if (n == 0) {
            return BigDecimal.ZERO;
        }
        List<BigDecimal> sorted = wealth.stream().sorted().toList();
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal v : sorted) {
            total = total.add(v);
        }
        if (total.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal weighted = BigDecimal.ZERO;
        for (int i = 0; i < n; i++) {
            weighted = weighted.add(BigDecimal.valueOf(i + 1L).multiply(sorted.get(i)));
        }
        BigDecimal g = weighted.multiply(BigDecimal.valueOf(2))
                .divide(total, 8, java.math.RoundingMode.HALF_UP)
                .subtract(BigDecimal.valueOf(n + 1))
                .divide(BigDecimal.valueOf(n), 8, java.math.RoundingMode.HALF_UP);
        if (g.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        if (g.compareTo(BigDecimal.ONE) > 0) {
            return BigDecimal.ONE;
        }
        return g;
    }

    /**
     * 动态税率：基础税率 + (最高税率 - 基础税率) × 基尼系数，财富越集中税率越高。
     */
    public static BigDecimal dynamicTaxRate(BigDecimal gini, BigDecimal baseRate, BigDecimal maxRate) {
        BigDecimal rate = baseRate.add(maxRate.subtract(baseRate).multiply(gini));
        if (rate.compareTo(baseRate) < 0) {
            return baseRate;
        }
        if (rate.compareTo(maxRate) > 0) {
            return maxRate;
        }
        return rate.setScale(4, java.math.RoundingMode.HALF_UP);
    }
}