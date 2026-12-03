package com.weshape.backend.calc;

/**
 * Wood pellets as people buy them (decided with Gál Timea, 2026-11-21): mostly in bags (15 kg in Europe,
 * 40 lb in the US, other sizes typed by the person), or by weight in kg, tonnes, or US short tons
 * (907 kg). Everything is turned into kg; the energy uses {@link Boiler#PELLETS_KWH_PER_TONNE}.
 */
public final class Pellets {

    /** The unit the person chose. */
    public enum Unit { BAG, KG, TONNE, SHORT_TON }

    /** The usual bag in Europe (ENplus bags), kg. */
    public static final double EU_BAG_KG = 15;
    /** The usual US bag, 40 lb, in kg. */
    public static final double US_BAG_KG = 40 * 0.45359237;
    /** A US short ton, 2,000 lb, in kg. */
    public static final double SHORT_TON_KG = 2000 * 0.45359237;

    private Pellets() {
    }

    /** Kilograms of pellets; [bagKg] is the bag's weight, used only for bags. */
    public static double kg(double amount, Unit unit, double bagKg) {
        if (!(amount >= 0)) throw new IllegalArgumentException("Pellets cannot be negative");
        return switch (unit) {
            case BAG -> {
                if (!(bagKg > 0)) throw new IllegalArgumentException("A bag must weigh something");
                yield amount * bagKg;
            }
            case KG -> amount;
            case TONNE -> amount * 1000;
            case SHORT_TON -> amount * SHORT_TON_KG;
        };
    }

    /** Energy in the pellets, kWh. */
    public static double kwh(double amount, Unit unit, double bagKg) {
        return kg(amount, unit, bagKg) / 1000 * Boiler.PELLETS_KWH_PER_TONNE;
    }
}
