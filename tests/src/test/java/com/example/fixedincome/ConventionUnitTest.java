package com.example.fixedincome;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Per-convention assertions against the independently hand-verified oracle table
 * (rows A–U). Each oracle's day count, year fraction, and dollar accrued interest
 * was computed by hand and re-checked by a separate adversarial pass before being
 * pinned here, so these are a true external check on the engine — not a snapshot
 * of whatever the code happens to produce.
 *
 * <p>The leap-year and end-of-month rows (B, D, J, M, P, Q, T, U) are the ones
 * that distinguish the conventions a model most often conflates.
 */
class ConventionUnitTest {

    private final AccrualEngine engine = new AccrualEngine();

    /** face=1000, rate=5%. {label, convention, start, end, dayCount, yearFraction(10dp), accrued(2dp)}. */
    static Stream<Arguments> oracles() {
        return Stream.of(
                Arguments.of("A", "30/360", "2024-01-31", "2024-07-31", 180, "0.5000000000", "25.00"),
                Arguments.of("B", "30/360", "2024-02-28", "2024-08-31", 183, "0.5083333333", "25.42"),
                Arguments.of("C", "30/360", "2024-08-31", "2025-02-28", 178, "0.4944444444", "24.72"),
                Arguments.of("D", "30/360", "2024-02-29", "2024-08-31", 182, "0.5055555556", "25.28"),
                Arguments.of("E", "30/360", "2024-05-31", "2024-06-30", 30, "0.0833333333", "4.17"),
                Arguments.of("F", "ACT/360", "2024-01-15", "2024-07-15", 182, "0.5055555556", "25.28"),
                Arguments.of("G", "ACT/360", "2024-02-15", "2024-03-15", 29, "0.0805555556", "4.03"),
                Arguments.of("H", "ACT/360", "2023-12-15", "2024-01-15", 31, "0.0861111111", "4.31"),
                Arguments.of("I", "ACT/360", "2024-12-31", "2025-01-31", 31, "0.0861111111", "4.31"),
                Arguments.of("J", "ACT/360", "2023-02-28", "2024-02-28", 365, "1.0138888889", "50.69"),
                Arguments.of("K", "ACT/365", "2023-01-01", "2023-07-01", 181, "0.4958904110", "24.79"),
                Arguments.of("L", "ACT/365", "2023-12-01", "2024-01-01", 31, "0.0849315068", "4.25"),
                Arguments.of("M", "ACT/365", "2024-01-01", "2025-01-01", 366, "1.0027397260", "50.14"),
                Arguments.of("N", "ACT/365", "2024-02-01", "2024-03-01", 29, "0.0794520548", "3.97"),
                Arguments.of("O", "ACT/365", "2023-06-15", "2023-12-15", 183, "0.5013698630", "25.07"),
                Arguments.of("P", "ACT/ACT", "2023-12-15", "2024-02-15", 62, "0.1695261621", "8.48"),
                Arguments.of("Q", "ACT/ACT", "2024-12-15", "2025-02-15", 62, "0.1697357587", "8.49"),
                Arguments.of("R", "ACT/ACT", "2023-01-15", "2023-07-15", 181, "0.4958904110", "24.79"),
                Arguments.of("S", "ACT/ACT", "2024-01-15", "2024-07-15", 182, "0.4972677596", "24.86"),
                Arguments.of("T", "ACT/ACT", "2024-08-15", "2025-02-15", 184, "0.5030690920", "25.15"),
                Arguments.of("U", "ACT/ACT", "2023-11-01", "2025-02-01", 458, "1.2520547945", "62.60")
        );
    }

    @ParameterizedTest(name = "oracle {0}: {1} {2}->{3}")
    @MethodSource("oracles")
    void matchesHandVerifiedOracle(String label, String convention, String start, String end,
                                   int expectedDays, String expectedFraction10dp, String expectedAccrued) {
        AccrualResult r = engine.accrue(
                BondTerms.of(1000.0, 0.05),
                AccrualPeriod.of(LocalDate.parse(start), LocalDate.parse(end)),
                DayCountConvention.fromCode(convention));

        assertEquals(expectedDays, r.dayCount(), "day count for oracle " + label);
        assertEquals(expectedFraction10dp,
                r.yearFraction().setScale(10, RoundingMode.HALF_UP).toPlainString(),
                "year fraction for oracle " + label);
        assertEquals(expectedAccrued, r.amount().toPlainString(), "accrued interest for oracle " + label);
    }

    @Test
    void thirtyThreeSixtyKeepsTheUsGuard_notEuropean() {
        // Oracle B: 30/360 US gives 183 because D1=28 (<30) leaves D2=31 un-clamped.
        // 30E/360 would clamp D2 to 30 unconditionally and give 182. Dropping the
        // guard is the model-trust A/B bug; this locks the US behavior.
        AccrualResult us = engine.accrue(BondTerms.of(1000.0, 0.05),
                AccrualPeriod.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 8, 31)),
                DayCountConvention.THIRTY_360);
        assertEquals(183, us.dayCount());
    }

    @Test
    void zeroAccrualOnIssueDate() {
        for (DayCountConvention c : DayCountConvention.values()) {
            AccrualResult r = engine.accrue(BondTerms.of(1000.0, 0.05),
                    AccrualPeriod.of(LocalDate.of(2024, 3, 15), LocalDate.of(2024, 3, 15)), c);
            assertEquals(0, r.dayCount(), "day count must be 0 on issue date for " + c);
            assertEquals(0, r.yearFraction().compareTo(BigDecimal.ZERO), "fraction must be 0 for " + c);
            assertEquals("0.00", r.amount().toPlainString(), "accrued must be 0.00 for " + c);
        }
    }

    @Test
    void unknownConventionFailsFast_doesNotSilentlyFallBack() {
        assertThrows(UnknownConventionException.class, () -> DayCountConvention.fromCode("BUS/252"));
        assertThrows(UnknownConventionException.class, () -> DayCountConvention.fromCode(null));
        assertThrows(UnknownConventionException.class, () -> DayCountConvention.fromLegacyCode(9));
    }

    @Test
    void legacyCodeRoundTrips() {
        for (DayCountConvention c : DayCountConvention.values()) {
            assertEquals(c, DayCountConvention.fromLegacyCode(c.legacyCode()));
        }
    }

    @Test
    void bondTermsUsesDecimalValueOf_notBinaryNoise() {
        // new BigDecimal(0.1) == 0.1000000000000000055..., the classic refactor
        // bug. BondTerms.of must use BigDecimal.valueOf and stay exact.
        assertEquals(0, BondTerms.of(0.1, 0.0).faceValue().compareTo(new BigDecimal("0.1")));
        assertEquals(0, BondTerms.of(1000.0, 0.075).couponRate().compareTo(new BigDecimal("0.075")));
    }

    @Test
    void moneyRoundingIsHalfUp_pinnedToLegacyContract() {
        assertEquals(RoundingMode.HALF_UP, MoneyMath.MONEY_ROUNDING);
        // 2.125 -> 2.13 under HALF_UP; HALF_EVEN would give 2.12.
        assertEquals("2.13", MoneyMath.roundMoney(new BigDecimal("2.125")).toPlainString());
    }
}
