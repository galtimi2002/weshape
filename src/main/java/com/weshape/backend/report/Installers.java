package com.weshape.backend.report;

/**
 * Installation is not in the report's prices (docs/decisions/2026-11-22-equipment-prices.md): the report points to
 * the companies WeShape Energy will work with, on its website, once that exists (Gál Timea, 2026-11-22).
 */
final class Installers {

    /** The sentence after "Installation is not included." and after any building work we do not price. */
    static final String SOON = "Coming soon on our website: the companies we work with in your country, who do this "
            + "work well, with their prices for your place.";

    /** Short form, for tables and lists. */
    static final String SOON_SHORT = "coming soon, from the companies on our website";

    /** The label of the price row: a typical range, not one product's price (Juliana and Gál Timea, 2026-11-22). */
    static final String PRICE = "Typical price";

    /** Said with every price: sellers differ, so the range is typical, not guaranteed. */
    static final String TYPICAL = "Prices differ between sellers: this is a typical range for the size, not a "
            + "guaranteed price for one product.";

    private Installers() {
    }
}
