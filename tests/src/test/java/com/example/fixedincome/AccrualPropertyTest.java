package com.example.fixedincome;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.time.api.Dates;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Year;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Invariants that must hold for <i>any</i> input, independent of the specific
 * numbers. These catch whole classes of refactor bug a fixed example set would
 * miss — a denominator swap, a lost year-split, an endpoint off-by-one — and
 * each maps to an entry in the convention spec. jqwik shrinks any failure to a
 * minimal counterexample.
 *
 * <p>Note: jqwik (not AssertJ) drives generation; AssertJ is used only for
 * readable assertions, via jqwik's bundled junit-platform engine.
 */
class AccrualPropertyTest {

    private static final AccrualEngine ENGINE = new AccrualEngine();
    private static final BondTerms TERMS = BondTerms.of(1000.0, 0.05);
    private static final BigDecimal TOLERANCE = new BigDecimal("0.000000001"); // 1e-9

    @Provide
    Arbitrary<LocalDate> dates() {
        return Dates.dates().between(LocalDate.of(2018, 1, 1), LocalDate.of(2030, 12, 31));
    }

    private BigDecimal fraction(DayCountConvention c, LocalDate s, LocalDate e) {
        return c.dayCount().yearFraction(s, e);
    }

    private BigDecimal amount(DayCountConvention c, LocalDate s, LocalDate e) {
        return ENGINE.accrue(TERMS, AccrualPeriod.of(s, e), c).amount();
    }

    // 1. Zero accrual when the period is empty (settlement == accrual start).
    @Property
    void zeroAccrualOnEmptyPeriod(@ForAll DayCountConvention c, @ForAll("dates") LocalDate d) {
        assertThat(fraction(c, d, d).compareTo(BigDecimal.ZERO)).isZero();
        assertThat(amount(c, d, d).compareTo(BigDecimal.ZERO)).isZero();
    }

    // 2. Year fraction is never negative for a well-formed period.
    @Property
    void fractionIsNonNegative(@ForAll DayCountConvention c, @ForAll("dates") LocalDate start,
                               @ForAll @IntRange(min = 0, max = 800) int days) {
        LocalDate end = start.plusDays(days);
        assertThat(fraction(c, start, end).signum()).isGreaterThanOrEqualTo(0);
    }

    // 3. Cross-convention ordering: ACT/365 fraction <= ACT/360 fraction (same span).
    //    Catches a 360/365 denominator swap during the copy-paste-to-strategy split.
    @Property
    void act365NotGreaterThanAct360(@ForAll("dates") LocalDate start,
                                    @ForAll @IntRange(min = 0, max = 800) int days) {
        LocalDate end = start.plusDays(days);
        BigDecimal a365 = fraction(DayCountConvention.ACT_365, start, end);
        BigDecimal a360 = fraction(DayCountConvention.ACT_360, start, end);
        assertThat(a365.compareTo(a360)).isLessThanOrEqualTo(0);
    }

    // 4. Fraction is non-decreasing as the end date moves later (every convention).
    @Property
    void fractionMonotonicInEndDate(@ForAll DayCountConvention c, @ForAll("dates") LocalDate start,
                                    @ForAll @IntRange(min = 0, max = 400) int k1,
                                    @ForAll @IntRange(min = 0, max = 400) int k2) {
        LocalDate mid = start.plusDays(k1);
        LocalDate end = mid.plusDays(k2);
        assertThat(fraction(c, start, mid).compareTo(fraction(c, start, end))).isLessThanOrEqualTo(0);
    }

    // 5. Additivity across a split date, exact for the constant-denominator conventions.
    @Property
    void additiveForActThreeSixtyAndActThreeSixtyFive(
            @ForAll("dates") LocalDate start,
            @ForAll @IntRange(min = 0, max = 400) int k1,
            @ForAll @IntRange(min = 0, max = 400) int k2) {
        LocalDate mid = start.plusDays(k1);
        LocalDate end = mid.plusDays(k2);
        for (DayCountConvention c : new DayCountConvention[]{DayCountConvention.ACT_360, DayCountConvention.ACT_365}) {
            BigDecimal whole = fraction(c, start, end);
            BigDecimal split = fraction(c, start, mid).add(fraction(c, mid, end));
            assertThat(whole.subtract(split).abs().compareTo(TOLERANCE)).isLessThanOrEqualTo(0);
        }
    }

    // 6. Additivity also holds for ACT/ACT-ISDA (within float tolerance) — the
    //    per-year split-and-sum is internally consistent across any cut point.
    @Property
    void additiveForActAct(@ForAll("dates") LocalDate start,
                           @ForAll @IntRange(min = 0, max = 400) int k1,
                           @ForAll @IntRange(min = 0, max = 400) int k2) {
        LocalDate mid = start.plusDays(k1);
        LocalDate end = mid.plusDays(k2);
        BigDecimal whole = fraction(DayCountConvention.ACT_ACT_ISDA, start, end);
        BigDecimal split = fraction(DayCountConvention.ACT_ACT_ISDA, start, mid)
                .add(fraction(DayCountConvention.ACT_ACT_ISDA, mid, end));
        assertThat(whole.subtract(split).abs().compareTo(TOLERANCE)).isLessThanOrEqualTo(0);
    }

    // 7. Within a single calendar year, ACT/ACT-ISDA reduces to days / thatYear's length.
    //    This is exactly what the legacy bug got wrong once a boundary was crossed.
    @Property
    void actActSingleYearUsesThatYearsLength(@ForAll("dates") LocalDate start,
                                             @ForAll @IntRange(min = 0, max = 364) int days) {
        LocalDate end = start.plusDays(days);
        Assume.that(start.getYear() == end.getYear());
        BigDecimal expected = BigDecimal.valueOf(days)
                .divide(BigDecimal.valueOf(Year.of(start.getYear()).length()),
                        DayCount.FRACTION_SCALE, DayCount.FRACTION_ROUNDING);
        assertThat(fraction(DayCountConvention.ACT_ACT_ISDA, start, end).compareTo(expected)).isZero();
    }

    // 8. A full calendar year of ACT/ACT-ISDA is exactly 1.0, leap or not.
    @Property
    void actActFullYearIsExactlyOne(@ForAll @IntRange(min = 2018, max = 2030) int year) {
        BigDecimal f = fraction(DayCountConvention.ACT_ACT_ISDA,
                LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1));
        assertThat(f.compareTo(BigDecimal.ONE)).isZero();
    }

    // 9. Accrued interest is non-decreasing in face value (more principal, never
    //    less interest). Exact linearity can't be asserted on already-rounded
    //    cents, but monotonicity is a clean, rounding-safe form of the same idea.
    @Property
    void amountMonotonicInFace(@ForAll DayCountConvention c, @ForAll("dates") LocalDate start,
                               @ForAll @IntRange(min = 0, max = 800) int days,
                               @ForAll @IntRange(min = 1, max = 10) int f1,
                               @ForAll @IntRange(min = 1, max = 10) int f2) {
        Assume.that(f1 <= f2);
        LocalDate end = start.plusDays(days);
        BigDecimal small = ENGINE.accrue(BondTerms.of(1000.0 * f1, 0.05), AccrualPeriod.of(start, end), c).amount();
        BigDecimal large = ENGINE.accrue(BondTerms.of(1000.0 * f2, 0.05), AccrualPeriod.of(start, end), c).amount();
        assertThat(small.compareTo(large)).isLessThanOrEqualTo(0);
    }

    // 11. The engine's rounded output is exactly roundMoney(face * rate * fraction),
    //     pinning the single rounding boundary (HALF_UP) end-to-end.
    @Property
    void amountEqualsRoundedProduct(@ForAll DayCountConvention c, @ForAll("dates") LocalDate start,
                                    @ForAll @IntRange(min = 0, max = 800) int days) {
        LocalDate end = start.plusDays(days);
        BigDecimal expected = MoneyMath.roundMoney(
                TERMS.faceValue().multiply(TERMS.couponRate()).multiply(fraction(c, start, end)));
        assertThat(amount(c, start, end).compareTo(expected)).isZero();
    }

    // 10. Zero coupon rate accrues nothing, always.
    @Property
    void zeroRateAccruesNothing(@ForAll DayCountConvention c, @ForAll("dates") LocalDate start,
                                @ForAll @IntRange(min = 0, max = 800) int days) {
        LocalDate end = start.plusDays(days);
        BigDecimal a = ENGINE.accrue(BondTerms.of(1000.0, 0.0), AccrualPeriod.of(start, end), c).amount();
        assertThat(a.compareTo(BigDecimal.ZERO)).isZero();
    }
}
