package com.weshape.backend.calc;

/**
 * Hot water and cooking for a household. Expert input v2, section 2.
 */
public final class Household {

    /** Hot water per person (about 40 L/day at 60 °C), kWh/yr [S2][S7]; careful 440–550, heavy up to 1,600. */
    public static final Range HOT_WATER_KWH_PER_PERSON = new Range(440, 800, 1600);
    /** Storage tank losses, kWh/yr: about 400 well insulated, up to 1,200 for an old tank [S7]. */
    public static final double TANK_LOSS_GOOD = 400;
    public static final double TANK_LOSS_OLD = 1200;
    /** Warmer cold-water inlet (15 °C instead of 10 °C): about 10% less [Derived: 45 ÷ 50]. */
    public static final double WARM_INLET_FACTOR = 0.9;

    /** Where the household is, for cooking defaults. */
    public enum Region { EUROPE, USA, AFRICA_LATAM }

    public enum CookingFuel { ELECTRIC, GAS }

    private Household() {
    }

    /** Hot water for the household, kWh/yr, tank losses included. */
    public static Range hotWaterKwh(int people, boolean oldTank, boolean warmInlet) {
        if (people <= 0) throw new IllegalArgumentException("A household has at least one person");
        Range use = HOT_WATER_KWH_PER_PERSON.times(people);
        if (warmInlet) use = use.times(WARM_INLET_FACTOR);
        return use.plus(Range.exactly(oldTank ? TANK_LOSS_OLD : TANK_LOSS_GOOD));
    }

    /**
     * Cooking per person, kWh/yr [Derived in the expert input]: Europe 150 electric or 200 gas (range
     * 100–350); USA about 400; Africa and parts of Latin America 300–350 of final energy (LPG or
     * electric) [S34]. Wood or charcoal is a fuel the user declares, not a default.
     */
    public static Range cookingKwhPerPerson(Region region, CookingFuel fuel) {
        return switch (region) {
            case EUROPE -> fuel == CookingFuel.ELECTRIC ? new Range(100, 150, 350) : new Range(100, 200, 350);
            case USA -> Range.exactly(400);
            case AFRICA_LATAM -> new Range(300, 325, 350);
        };
    }

    /** Gas per electricity for the same cooking: 200 ÷ 150 [expert §2: Europe 200 kWh gas, 150 electric a person]. */
    public static final double GAS_PER_ELECTRIC_COOKING = 200.0 / 150.0;

    /**
     * Electricity for cooking a year by how often and for how many (KAN-340, decided by Gál Timea, 2026-12-15):
     * rarely 250 kWh; once a day or more, 1–3 people 600, 4 people 700, 5–10 people 1,000, 11–18 people 1,500,
     * more than 18 people 2,000. No published source gives these bands: a team decision from measured EU
     * households, 475 kWh a year (UK, Wood and Newborough 2003) and 568 (France, Sidler et al. 2000), and EU new
     * electric hobs (231) and ovens (84) (European Commission, Ecodesign Impact Accounting 2024).
     *
     * @param cookOften "rarely", "once" or "more"
     */
    public static double cookingElectricKwhByHousehold(String cookOften, int people) {
        if ("rarely".equals(cookOften)) return 250;
        if (people <= 3) return 600;
        if (people == 4) return 700;
        if (people <= 10) return 1000;
        if (people <= 18) return 1500;
        return 2000;
    }

    /**
     * Cooking a year for the household, kWh of the fuel. In Europe, when the person said how often they cook,
     * the household bands above (gas: × {@link #GAS_PER_ELECTRIC_COOKING}, Gál Timea, 2026-12-20); otherwise,
     * and outside Europe, the expert's value a person × people.
     */
    public static Range cookingKwh(Region region, CookingFuel fuel, int people, String cookOften) {
        boolean known = "rarely".equals(cookOften) || "once".equals(cookOften) || "more".equals(cookOften);
        if (region == Region.EUROPE && known) {
            double e = cookingElectricKwhByHousehold(cookOften, people);
            return Range.exactly(fuel == CookingFuel.GAS ? e * GAS_PER_ELECTRIC_COOKING : e);
        }
        return cookingKwhPerPerson(region, fuel).times(people);
    }
}
