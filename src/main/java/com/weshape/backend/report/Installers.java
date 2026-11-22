package com.weshape.backend.report;

/**
 * Installation is not in the report's prices (docs/decisions/2026-11-22-equipment-prices.md): the report points to
 * the companies WeShape Energy will work with, on its website, once that exists (Timi, 2026-11-22).
 */
final class Installers {

    /** The sentence after "Installation is not included." and after any building work we do not price. */
    static final String SOON = "Coming soon on our website: the companies we work with in your country, who do this "
            + "work well, with their prices for your place.";

    /** Short form, for tables and lists. */
    static final String SOON_SHORT = "coming soon, from the companies on our website";

    private Installers() {
    }
}
