package com.dailyfinance.api.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Money {

    private static final int SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Money() {
    }

    public static BigDecimal amount(BigDecimal value) {
        return value.setScale(SCALE, ROUNDING);
    }

    public static BigDecimal percentChange(BigDecimal gain, BigDecimal base) {
        if (base.signum() == 0) {
            return null;
        }
        return gain.multiply(HUNDRED).divide(base, SCALE, ROUNDING);
    }
}
