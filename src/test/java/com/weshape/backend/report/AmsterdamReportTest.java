package com.weshape.backend.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.weshape.backend.assessment.Assessment;
import com.weshape.backend.assessment.ReportDates;
import com.weshape.backend.assessment.SampleAnswers;
import com.weshape.backend.bio.BioPoint;
import com.weshape.backend.geo.GeoPoint;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.solar.SolarGrid;
import com.weshape.backend.solar.SolarLayer;
import com.weshape.backend.solar.SolarPoint;
import com.weshape.backend.wind.WindPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A second example for a look (Gál Timea, 2026-11-22): a terraced house in Amsterdam, heated by gas, bills in euros.
 * The sun comes from the bundled PVGIS grid; the climate is about Amsterdam's long-term monthly means; wind,
 * biomass and ground are made-up demonstration values. Written to target/report-amsterdam.pdf.
 */
@DisplayName("Example report: Amsterdam")
class AmsterdamReportTest {

    static final double LAT = 52.3676, LON = 4.8852;
    /** About Amsterdam's monthly mean temperatures, °C, January first (demonstration). */
    static final double[] AMSTERDAM = {3.6, 3.9, 6.5, 9.8, 13.4, 16.2, 18.4, 18.0, 15.1, 11.3, 7.3, 4.4};

    static ObjectNode answers() {
        ObjectNode a = SampleAnswers.answers();
        a.putObject("place").put("lat", LAT).put("lon", LON).put("title", "Keizersgracht 100").put("detail", "Amsterdam");
        a.put("era", "from1960").put("material", "brick").put("currency", "EUR").put("cuts", "never");
        a.remove("cutLength");
        a.putArray("electricityKwh").add(290).add(260).add(240);
        a.putArray("paid").add(81).add(73).add(67);
        a.putArray("gasAmount").add(210).add(190).add(150);
        a.putArray("gasPaid").add(284).add(257).add(203);
        return a;
    }

    static Assessment assessment() {
        Assessment a = new Assessment();
        a.setReportNumber("WSE-2026-11-00002");
        a.setStartedOn(LocalDate.of(2026, 11, 18));
        a.setMadeOn(LocalDate.of(2026, 11, 22));
        a.setValidUntil(ReportDates.validUntil(LocalDate.of(2026, 11, 22)));
        a.setLanguage("en");
        a.setCountry("NL");
        a.setUnitSystem(UnitSystem.METRIC);
        a.setCurrency("EUR");
        a.setLatitude(LAT);
        a.setLongitude(LON);
        a.setAddress("Keizersgracht 100, Amsterdam, Netherlands");
        return a;
    }

    static Resources.Found found() {
        SolarGrid grid = new SolarGrid();
        SolarPoint sun = new SolarPoint(LAT, LON, grid.value(SolarLayer.GTI, LAT, LON), grid.value(SolarLayer.PVOUT, LAT, LON),
                grid.value(SolarLayer.OPTA, LAT, LON), null, null, "PVGIS-SARAH3", false);
        WindPoint wind = new WindPoint(LAT, LON, List.of(new WindPoint.Speed(10, 4.4), new WindPoint.Speed(50, 5.9),
                new WindPoint.Speed(100, 6.9)), 6.9, 330.0, "Global Wind Atlas 4.0 (DTU, World Bank Group)");
        BioPoint bio = new BioPoint(LAT, LON, 0.3, 20, 5, 25, 90, 900, 25, "MapSPAM 2020 (IFPRI) · ESA CCI Biomass");
        GeoPoint geo = new GeoPoint(LAT, LON, 11.0, 60.0, List.of(new GeoPoint.Depth(1, 35.0)), 2.2, "SoilTemp · GHFDB");
        return new Resources.Found(sun, false, wind, false, null, false, bio, false, geo, false);
    }

    @Test
    @DisplayName("an Amsterdam house: the whole report as PDF, in euros")
    void amsterdam() throws IOException {
        byte[] pdf = ReportPdf.render(ReportService.html(assessment(), answers(), AMSTERDAM, found()));
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target", "report-amsterdam.pdf"), pdf);
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        String t = ReportPdfTest.text(pdf);
        assertThat(t).contains("WSE-2026-11-00002", "Keizersgracht 100, Amsterdam, Netherlands", "€");
    }
}
