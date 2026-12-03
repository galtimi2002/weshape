package com.weshape.backend.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.weshape.backend.calc.RoofPlanes;

import java.util.ArrayList;
import java.util.List;

/**
 * The roof as the person drew it in the app's 3D step: their building's outline from the map, the
 * shape, the pitch and what stands on it. Read by the rooftop solar, by "Your situation", and by
 * the answers check: with a drawn roof its size and the way it faces are not asked any more
 * (Gál Timea, 2026-12-03).
 */
public final class DrawnRoof {

    private DrawnRoof() {
    }

    /** The planes of the roof drawn in [answers], or null when the app gave none (a block of flats, an older assessment). */
    public static RoofPlanes.Roof of(JsonNode a) {
        if (a.path("noPlot").asBoolean(false)) return null;
        JsonNode main = null;
        for (JsonNode b : a.path("around")) {
            if (b.path("main").asBoolean(false)) main = b;
        }
        if (main == null || !main.path("outline").isArray() || main.path("outline").size() < 3) return null;
        List<double[]> lonLat = new ArrayList<>();
        for (JsonNode p : main.path("outline")) {
            if (p.isArray() && p.size() >= 2) lonLat.add(new double[]{p.get(0).asDouble(), p.get(1).asDouble()});
        }
        if (lonLat.size() < 3) return null;
        String shape = a.path("roofShape").asText("");
        if (shape.isEmpty()) {
            shape = switch (main.path("roofShape").asText("")) {
                case "flat" -> "flat";
                case "gambrel" -> "gambrel";
                case "hipped", "pyramidal", "half_hipped", "mansard" -> "hip";
                default -> "gable";
            };
        }
        // What stands on the roof belongs to this building only when it was drawn on it.
        List<RoofPlanes.Thing> things = new ArrayList<>();
        if (main.path("id").asText("").equals(a.path("homeFor").asText(null))) {
            for (JsonNode t : a.path("roofThings")) {
                things.add(new RoofPlanes.Thing(t.path("kind").asText("other"), t.path("x").asDouble(), t.path("y").asDouble()));
            }
        }
        return RoofPlanes.of(RoofPlanes.metres(lonLat), shape, RoofPlanes.pitchDeg(a.path("roofPitch").asText("")), things);
    }
}
