package com.example.fixedincome;

/**
 * Coupon payment frequency, with the month step each implies. Replaces the
 * hard-coded {@code Calendar.add(Calendar.MONTH, 6)} the legacy schedule walker
 * used (semiannual was the only frequency it supported).
 */
public enum CouponFrequency {

    ANNUAL(12),
    SEMI_ANNUAL(6),
    QUARTERLY(3);

    private final int monthStep;

    CouponFrequency(int monthStep) {
        this.monthStep = monthStep;
    }

    public int monthStep() {
        return monthStep;
    }

    /** Coupon payments per year. */
    public int perYear() {
        return 12 / monthStep;
    }
}
