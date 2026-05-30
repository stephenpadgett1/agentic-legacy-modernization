package com.example.fixedincome;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * A single day-count convention. One implementation per convention; each is
 * stateless, immutable, and thread-safe. This replaces the legacy god-method's
 * int if-else dispatch over {@code 0|1|2|3}.
 *
 * <p>{@code dayCount} returns the convention's integer day count between two
 * dates (start inclusive, end exclusive). {@code yearFraction} returns the
 * year fraction at {@link #FRACTION_SCALE} decimal places — high enough that
 * the single money-rounding step in {@link MoneyMath} is the only place
 * precision is lost.
 */
public interface DayCount {

    /** Year-fraction working precision. Money is rounded once, later, in {@link MoneyMath}. */
    int FRACTION_SCALE = 12;

    /** Year-fraction division rounding. Not money rounding — see {@link MoneyMath}. */
    RoundingMode FRACTION_ROUNDING = RoundingMode.HALF_UP;

    /** Integer day count for this convention; start inclusive, end exclusive. */
    int dayCount(LocalDate start, LocalDate end);

    /** Year fraction for this convention at {@link #FRACTION_SCALE} dp. */
    BigDecimal yearFraction(LocalDate start, LocalDate end);
}
