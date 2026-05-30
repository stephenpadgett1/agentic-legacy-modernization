package com.example.fixedincome;

import com.example.fixedincome.conventions.ActualActualIsda;
import com.example.fixedincome.conventions.ActualThreeSixty;
import com.example.fixedincome.conventions.ActualThreeSixtyFive;
import com.example.fixedincome.conventions.ThirtyThreeSixty;

/**
 * The supported day-count conventions, each bound to its strategy. Replaces the
 * legacy dual-typed (String at one entry point, int field at another) dispatch
 * that silently fell back to a buggy default branch on anything unrecognized.
 *
 * <p>{@link #legacyCode()} maps back to the integers persisted in the legacy
 * trade DB, so the modernized engine can read old records; {@link #fromCode(String)}
 * and {@link #fromLegacyCode(int)} both throw {@link UnknownConventionException}
 * rather than guessing.
 */
public enum DayCountConvention {

    THIRTY_360(0, "30/360", new ThirtyThreeSixty()),
    ACT_360(1, "ACT/360", new ActualThreeSixty()),
    ACT_365(2, "ACT/365", new ActualThreeSixtyFive()),
    ACT_ACT_ISDA(3, "ACT/ACT", new ActualActualIsda());

    private final int legacyCode;
    private final String code;
    private final DayCount dayCount;

    DayCountConvention(int legacyCode, String code, DayCount dayCount) {
        this.legacyCode = legacyCode;
        this.code = code;
        this.dayCount = dayCount;
    }

    public int legacyCode() {
        return legacyCode;
    }

    public String code() {
        return code;
    }

    public DayCount dayCount() {
        return dayCount;
    }

    /** Resolve a textual code (e.g. "ACT/ACT" or "ACT/ACT-ISDA"); never falls back silently. */
    public static DayCountConvention fromCode(String code) {
        if (code != null) {
            String normalized = code.trim().toUpperCase();
            if (normalized.equals("ACT/ACT-ISDA")) {
                return ACT_ACT_ISDA;
            }
            for (DayCountConvention c : values()) {
                if (c.code.equals(normalized)) {
                    return c;
                }
            }
        }
        throw new UnknownConventionException("unknown day-count convention: " + code);
    }

    /** Resolve a legacy integer code (0..3) from the trade DB; never falls back silently. */
    public static DayCountConvention fromLegacyCode(int legacyCode) {
        for (DayCountConvention c : values()) {
            if (c.legacyCode == legacyCode) {
                return c;
            }
        }
        throw new UnknownConventionException("unknown legacy convention code: " + legacyCode);
    }
}
