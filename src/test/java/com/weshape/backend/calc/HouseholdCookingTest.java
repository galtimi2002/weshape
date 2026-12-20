package com.weshape.backend.calc;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** KAN-340: cooking by how often and how many (Gál Timea, 2026-12-15 and 2026-12-20). */
class HouseholdCookingTest {

    @Test
    @DisplayName("the household bands: rarely 250; daily 1–3: 600, 4: 700, 5–10: 1,000, 11–18: 1,500, more: 2,000")
    void bands() {
        assertThat(Household.cookingElectricKwhByHousehold("rarely", 12)).isEqualTo(250);
        assertThat(Household.cookingElectricKwhByHousehold("once", 1)).isEqualTo(600);
        assertThat(Household.cookingElectricKwhByHousehold("more", 3)).isEqualTo(600);
        assertThat(Household.cookingElectricKwhByHousehold("once", 4)).isEqualTo(700);
        assertThat(Household.cookingElectricKwhByHousehold("once", 5)).isEqualTo(1000);
        assertThat(Household.cookingElectricKwhByHousehold("more", 10)).isEqualTo(1000);
        assertThat(Household.cookingElectricKwhByHousehold("once", 11)).isEqualTo(1500);
        assertThat(Household.cookingElectricKwhByHousehold("once", 18)).isEqualTo(1500);
        assertThat(Household.cookingElectricKwhByHousehold("once", 19)).isEqualTo(2000);
    }

    @Test
    @DisplayName("in Europe with the answer: the bands, gas × 200 ÷ 150; without it, or elsewhere: a person's value × people")
    void choice() {
        var eu = Household.Region.EUROPE;
        assertThat(Household.cookingKwh(eu, Household.CookingFuel.ELECTRIC, 4, "once").typical()).isEqualTo(700);
        assertThat(Household.cookingKwh(eu, Household.CookingFuel.GAS, 4, "once").typical()).isCloseTo(700 * 200.0 / 150, within(1e-9));
        assertThat(Household.cookingKwh(eu, Household.CookingFuel.ELECTRIC, 4, null).typical()).isEqualTo(600);
        assertThat(Household.cookingKwh(Household.Region.USA, Household.CookingFuel.ELECTRIC, 4, "once").typical()).isEqualTo(1600);
    }
}
