package com.example.fixedincome;

import java.math.BigDecimal;

/**
 * Immutable result of an accrual calculation. Replaces the legacy pattern of
 * stashing {@code lastDayCount} / {@code lastYearFraction} in shared static
 * fields and reading them back out after the call.
 *
 * @param dayCount     integer day count under the chosen convention
 * @param yearFraction year fraction (full working precision)
 * @param amount       accrued interest, rounded to cents by {@link MoneyMath}
 */
public record AccrualResult(int dayCount, BigDecimal yearFraction, BigDecimal amount) {
}
