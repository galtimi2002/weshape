package com.weshape.backend.calc;

/**
 * A generator's fuel in kWh (KAN-216, decided with Gál Timea, 2026-12-19; how each figure is worked
 * out: docs/research/generator-fuel.md).
 *
 * <p>Two figures for a litre:
 * <ul>
 *   <li>the energy in the fuel: net calorific value [G1] × density [G2];</li>
 *   <li>the electricity the generator gives out from it, which is what the report counts: makers' data
 *       for small home generators, as a range from part load to full load [G3, G4].</li>
 * </ul>
 * When the person does not know the fuel, or the answers are from before it was asked, petrol is used
 * (most small home generators run on it) and the report says so.
 */
public final class GeneratorFuel {

    /** What the generator runs on. */
    public enum Kind { DIESEL, PETROL }

    /** Net calorific value, MJ per kg: gas/diesel oil and motor gasoline, IPCC 2006 [G1]. */
    static final double DIESEL_MJ_PER_KG = 43.0;
    static final double PETROL_MJ_PER_KG = 44.3;
    /** kg per litre at 15 °C: the middle of the EU reference fuels' limits [G2], diesel B7 833–837, petrol E5 743–756 kg/m³. */
    static final double DIESEL_KG_PER_LITRE = 0.835;
    static final double PETROL_KG_PER_LITRE = 0.7495;
    /** 1 kWh = 3.6 MJ. */
    static final double MJ_PER_KWH = 3.6;

    /**
     * kWh of electricity from a litre of petrol: Honda EU22i (1.8 kW rated, 3.6 L tank) [G3]: 3.2 h at
     * rated load → 1.8 × 3.2 / 3.6 = 1.6; 8.1 h at ¼ load → 0.45 × 8.1 / 3.6 = 1.0. Used: the middle.
     */
    public static final Range PETROL_ELECTRIC_KWH_PER_LITRE = new Range(1.0, 1.3, 1.6);
    /**
     * kWh of electricity from a litre of diesel: Yanmar YDG3700V (3.0 kVA, power factor 1, 13 L tank)
     * [G4]: 10.5 h at full capacity → 3.0 × 10.5 / 13 = 2.4. Low end [Judgement, WeShape]: lower by the
     * same share as the petrol generator at half load, 2.4 × 1.3 / 1.6 ≈ 2.0. Used: the middle.
     */
    public static final Range DIESEL_ELECTRIC_KWH_PER_LITRE = new Range(2.0, 2.2, 2.4);

    private GeneratorFuel() {
    }

    /** "diesel" or "petrol"; anything else ("unknown", not answered): null. */
    public static Kind of(String answer) {
        if ("diesel".equals(answer)) return Kind.DIESEL;
        if ("petrol".equals(answer)) return Kind.PETROL;
        return null;
    }

    /** Energy in a litre of the fuel, kWh: diesel 43.0 × 0.835 / 3.6 ≈ 9.97, petrol 44.3 × 0.7495 / 3.6 ≈ 9.22. */
    public static double fuelKwhPerLitre(Kind kind) {
        return kind == Kind.DIESEL
                ? DIESEL_MJ_PER_KG * DIESEL_KG_PER_LITRE / MJ_PER_KWH
                : PETROL_MJ_PER_KG * PETROL_KG_PER_LITRE / MJ_PER_KWH;
    }

    /** Electricity the generator gives out from a litre, kWh. */
    public static Range electricKwhPerLitre(Kind kind) {
        return kind == Kind.DIESEL ? DIESEL_ELECTRIC_KWH_PER_LITRE : PETROL_ELECTRIC_KWH_PER_LITRE;
    }

    /** The fuel for its CO₂ ({@link Co2}). */
    public static Co2.Fuel co2Fuel(Kind kind) {
        return kind == Kind.DIESEL ? Co2.Fuel.HEATING_OIL : Co2.Fuel.MOTOR_GASOLINE;
    }
}
