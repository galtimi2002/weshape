package com.weshape.backend.assessment;

/**
 * Which report an assessment gets (decided with Gál Timea, 2026-12-15). Payment comes last; until then the
 * app lets the person pick the type for testing (Free, Premium one-time, Premium regenerable).
 */
public enum ReportTier {
    /** The free basic report: download only. */
    FREE,
    /** The full report, one-time (249 RON): download only, never regenerated. */
    PREMIUM1,
    /** The updated report (349 RON a year): download and regenerate on fresh data for a year. */
    PREMIUM2,
    /** The unlimited plan (1,000 RON a year): not built yet, so the app cannot pick it. */
    PREMIUM3;

    /** The last part of the report number: FREE, or PREMIUM for every paid type. */
    public String numberSuffix() {
        return this == FREE ? "FREE" : "PREMIUM";
    }

    /** Whether the report can be regenerated on fresh data. */
    public boolean regenerable() {
        return this == PREMIUM2;
    }

    /** The types the app may send for now; null when the text is none of them. */
    public static ReportTier chosen(String text) {
        if (text == null) return null;
        try {
            ReportTier t = valueOf(text.trim().toUpperCase(java.util.Locale.ROOT));
            return t == PREMIUM3 ? null : t;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
