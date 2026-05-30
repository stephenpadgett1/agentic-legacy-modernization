package com.example.fixedincome;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Immutable bond economics: par value and annual coupon rate. Replaces the
 * legacy public mutable {@code double faceValue} / {@code double couponRate}
 * fields that callers poked directly.
 *
 * <p>Money values are {@link BigDecimal}. The {@link #of(double, double)} factory
 * uses {@link BigDecimal#valueOf(double)} (canonical decimal form), never
 * {@code new BigDecimal(double)} (which captures binary-float noise) — that
 * distinction is itself one of the refactor bugs the harness guards against.
 */
public record BondTerms(BigDecimal faceValue, BigDecimal couponRate) {

    public BondTerms {
        Objects.requireNonNull(faceValue, "faceValue");
        Objects.requireNonNull(couponRate, "couponRate");
        if (faceValue.signum() < 0) {
            throw new IllegalArgumentException("faceValue must be non-negative: " + faceValue);
        }
        if (couponRate.signum() < 0) {
            throw new IllegalArgumentException("couponRate must be non-negative: " + couponRate);
        }
    }

    /** Convenience factory from primitives, using the safe BigDecimal.valueOf path. */
    public static BondTerms of(double faceValue, double couponRate) {
        return new BondTerms(BigDecimal.valueOf(faceValue), BigDecimal.valueOf(couponRate));
    }
}
