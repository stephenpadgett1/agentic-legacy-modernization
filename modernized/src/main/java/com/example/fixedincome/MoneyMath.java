package com.example.fixedincome;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The single money-rounding boundary for the whole engine.
 *
 * <p><b>This rounding rule was pinned by hand, not chosen by the model.</b> The
 * "obvious" modern choice is {@link RoundingMode#HALF_EVEN} (banker's rounding),
 * and an LLM will reach for it. But the legacy engine rounds with
 * {@code Math.round(x * 100.0) / 100.0}, which is HALF_UP. Switching to
 * HALF_EVEN would silently change the paid amount on every half-cent boundary
 * and break behavioral equivalence. So we keep HALF_UP to match the legacy
 * contract, and a move to HALF_EVEN is tracked as a separate, sanctioned change
 * — never smuggled into a refactor. See README "Where I did not let the LLM decide."
 */
public final class MoneyMath {

    /** Cents. */
    public static final int MONEY_SCALE = 2;

    /** HALF_UP — pinned to match legacy {@code Math.round}. Do not change casually. */
    public static final RoundingMode MONEY_ROUNDING = RoundingMode.HALF_UP;

    private MoneyMath() {
    }

    /** Round a money amount to cents using the pinned rule. */
    public static BigDecimal roundMoney(BigDecimal amount) {
        return amount.setScale(MONEY_SCALE, MONEY_ROUNDING);
    }
}
