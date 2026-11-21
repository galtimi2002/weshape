package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.bio.BioPoint;
import com.weshape.backend.geo.GeoPoint;
import com.weshape.backend.hydro.HydroPoint;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.report.Resources.Confidence;
import com.weshape.backend.report.Resources.Kind;
import com.weshape.backend.report.Resources.Result;
import com.weshape.backend.report.Resources.Row;
import com.weshape.backend.solar.SolarPoint;
import com.weshape.backend.wind.WindPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** docs/decisions/2026-11-22-report-resources.md: the resources at the address and what they mean here. */
@DisplayName("Report: resource data at the address")
class ResourcesTest {

    static final double LAT = 46.77;
    static final ReportFormat RO = new ReportFormat("RO", UnitSystem.METRIC, "RON");

    static SolarPoint solarPoint() {
        return new SolarPoint(LAT, 23.59, 1450, 1220, 35, null, null, "PVGIS-SARAH3", false);
    }

    static WindPoint wind(double at50) {
        return new WindPoint(LAT, 23.59, List.of(new WindPoint.Speed(10, 3.2), new WindPoint.Speed(50, at50),
                new WindPoint.Speed(100, 5.0)), 5.0, 150.0, "Global Wind Atlas 4.0 (DTU, World Bank Group)");
    }

    /** A reach: distance (km), driest-month flow (m³/s), drop (m) over its length (km). */
    static HydroPoint river(double km, double dryM3s, double headM, double reachKm) {
        return new HydroPoint(LAT, 23.59, km, 0, 0, dryM3s * 3, dryM3s, dryM3s * 5, headM, reachKm, 0.10, 0.8, "RiverATLAS");
    }

    static BioPoint bio() {
        return new BioPoint(LAT, 23.59, 0.8, 80, 40, 120, 500, 6000, 25, "MapSPAM 2020 (IFPRI) · ESA CCI Biomass");
    }

    static GeoPoint geo() {
        return new GeoPoint(LAT, 23.59, 10.5, 70.0, List.of(new GeoPoint.Depth(1, 32.1)), 2.5, "SoilTemp · GHFDB");
    }

    static Resources.Found found(WindPoint w, HydroPoint h) {
        return new Resources.Found(solarPoint(), false, w, false, h, false, bio(), false, geo(), false);
    }

    static Row row(ObjectNode a, Resources.Found found, Kind kind) {
        return Resources.of(a, RO, LAT, found).stream().filter(r -> r.kind() == kind).findFirst().orElseThrow();
    }

    static String plain(String s) {
        return s.replace(' ', ' ');
    }

    @Test
    @DisplayName("sun: the yield at the best tilt, and on the person's roof by the expert's factors")
    void solar() {
        ObjectNode a = SampleAnswers.answers(); // south roof
        Row r = row(a, found(wind(4.1), null), Kind.SOLAR);
        assertThat(plain(r.value())).startsWith("1,220 kWh/kWp a year at the best tilt (35°, facing south)")
                .endsWith("On your roof (facing south): about 1,220 kWh/kWp");
        assertThat(r.result()).isEqualTo(Result.AVAILABLE);
        assertThat(r.confidence()).isEqualTo(Confidence.HIGH);

        a.put("facing", "north"); // 40–55% of the best
        assertThat(plain(row(a, found(wind(4.1), null), Kind.SOLAR).value())).endsWith("(facing north): 490–670 kWh/kWp");
        a.put("facing", "eastWest"); // 75–85%
        assertThat(plain(row(a, found(wind(4.1), null), Kind.SOLAR).value())).endsWith("(facing east–west): 920–1,040 kWh/kWp");
    }

    @Test
    @DisplayName("wind at a 20 m tower: 4.1 m/s at 50 m is about 3.2 m/s in the middle case, ruled out under 4.5")
    void windTooLow() {
        Row r = row(SampleAnswers.answers(), found(wind(4.1), null), Kind.WIND);
        // 4.1 × (20/50)^0.14 × 0.89 (some trees or buildings)
        double hub = 4.1 * Math.pow(20.0 / 50, 0.14) * 0.89;
        assertThat(plain(r.value())).contains("4.1 m/s at 50 m").contains("about " + RO.number(hub, 1) + " m/s");
        assertThat(r.result()).isEqualTo(Result.RULED_OUT);
        assertThat(plain(r.why())).isEqualTo("Below 4.5 m/s, too little for a small turbine");
    }

    @Test
    @DisplayName("wind: open land 5.5 m/s at 20 m is good; the same in a suburb is ruled out; in between possible")
    void windSurroundings() {
        ObjectNode a = SampleAnswers.answers();
        double at50ForGood = 5.6 / Math.pow(20.0 / 50, 0.14); // 5.6 m/s at 20 m in the open
        a.put("wind", "open");
        assertThat(row(a, found(wind(at50ForGood), null), Kind.WIND).result()).isEqualTo(Result.GOOD);
        a.put("wind", "lots"); // × 0.65
        assertThat(row(a, found(wind(at50ForGood), null), Kind.WIND).result()).isEqualTo(Result.RULED_OUT);
        a.put("wind", "some"); // × 0.89 → about 5.0
        Row maybe = row(a, found(wind(at50ForGood), null), Kind.WIND);
        assertThat(maybe.result()).isEqualTo(Result.POSSIBLE);
        assertThat(plain(maybe.why())).contains("measure the wind on site");
    }

    @Test
    @DisplayName("water: further than 500 m not assessed; too little drop ruled out; a good stream possible")
    void hydro() {
        ObjectNode a = SampleAnswers.answers();
        assertThat(row(a, found(wind(4), null), Kind.HYDRO).result()).isEqualTo(Result.NOT_ASSESSED);
        assertThat(plain(row(a, found(wind(4), null), Kind.HYDRO).value())).isEqualTo("No river on the map within 2 km");

        assertThat(row(a, found(wind(4), river(0.8, 0.2, 30, 3)), Kind.HYDRO).result()).isEqualTo(Result.NOT_ASSESSED);

        Row flat = row(a, found(wind(4), river(0.3, 0.4, 2, 3)), Kind.HYDRO); // 0.2 m over 300 m
        assertThat(flat.result()).isEqualTo(Result.RULED_OUT);
        assertThat(plain(flat.why())).isEqualTo("Less than 3 m of drop");

        // 9 m over 300 m, 18 L/s in the dry season after 10% for nature: 5 × 9 × 18 = 810 W.
        Row good = row(a, found(wind(4), river(0.2, 0.02, 9, 0.3)), Kind.HYDRO);
        assertThat(good.result()).isEqualTo(Result.POSSIBLE);
        assertThat(plain(good.why())).startsWith("About 810 W all year").contains("Check that you can reach it");

        a.put("river", "cannot");
        assertThat(row(a, found(wind(4), river(0.2, 0.02, 9, 0.3)), Kind.HYDRO).result()).isEqualTo(Result.NOT_ASSESSED);
        a.put("river", "others");
        assertThat(plain(row(a, found(wind(4), river(0.2, 0.02, 9, 0.3)), Kind.HYDRO).why())).contains("someone else’s land");
    }

    @Test
    @DisplayName("biomass: biogas from 20 kg of manure a day (4 cattle × 20 kg); food waste alone is not enough")
    void biomass() {
        ObjectNode a = SampleAnswers.answers();
        Row none = row(a, found(wind(4), null), Kind.BIOMASS);
        assertThat(none.result()).isEqualTo(Result.RULED_OUT);
        assertThat(plain(none.value())).startsWith("No animals, food waste or crop residue at home. Within 25 km: about 120,000 t");

        a.put("foodWastePerWeek", 5).put("foodWasteUnit", "kg");
        assertThat(row(a, found(wind(4), null), Kind.BIOMASS).why()).isEqualTo("Biogas needs animals: food waste alone is not enough");

        a.putObject("animalCounts").put("cattle", 4);
        Row cows = row(a, found(wind(4), null), Kind.BIOMASS);
        assertThat(plain(cows.value())).startsWith("About 80 kg of manure a day from your animals, 5 kg of food waste a week");
        assertThat(cows.result()).isEqualTo(Result.POSSIBLE);

        a.putObject("animalCounts").put("poultry", 20); // 20 × 0.12 kg
        assertThat(row(a, found(wind(4), null), Kind.BIOMASS).result()).isEqualTo(Result.RULED_OUT);
    }

    @Test
    @DisplayName("the ground: for a ground-source heat pump; deeper down for information")
    void ground() {
        Row r = row(SampleAnswers.answers(), found(wind(4), null), Kind.GEOTHERMAL);
        assertThat(plain(r.value())).isEqualTo(
                "Ground near the surface about 10.5 °C through the year; 1,000 m deep about 32.1 °C (heat flow 70 mW/m²)");
        assertThat(r.result()).isEqualTo(Result.AVAILABLE);
    }

    @Test
    @DisplayName("nothing on the map, or the data unreadable: said so, never a guess")
    void missing() {
        var none = new Resources.Found(null, true, null, false, null, true, null, false, null, false);
        List<Row> rows = Resources.of(SampleAnswers.answers(), RO, LAT, none);
        assertThat(rows).extracting(Row::result).containsExactly(Result.NO_DATA, Result.NO_DATA, Result.NO_DATA,
                Result.RULED_OUT, Result.NO_DATA);
        assertThat(rows.get(0).value()).isEqualTo("The solar data could not be read just now");
        assertThat(rows.get(1).value()).isEqualTo("No wind data at this place");
    }

    @Test
    @DisplayName("US units: mph, feet, °F")
    void us() {
        ObjectNode a = SampleAnswers.answers();
        ReportFormat us = new ReportFormat("US", UnitSystem.US, "USD");
        List<Row> rows = Resources.of(a, us, LAT, found(wind(4.1), river(0.3, 0.4, 2, 3)));
        assertThat(plain(rows.get(1).value())).contains("9.2 mph at 164 ft").contains("66 ft tower");
        assertThat(plain(rows.get(1).why())).isEqualTo("Below 10.1 mph, too little for a small turbine");
        assertThat(plain(rows.get(4).value())).contains("50.9 °F");
    }
}
