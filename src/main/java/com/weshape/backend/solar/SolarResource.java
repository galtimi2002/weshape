package com.weshape.backend.solar;

/**
 * Where solar values come from.
 *
 * <p>Today {@link ExampleSolarResource}; later the Global Solar Atlas rasters for the map and
 * PVGIS for monthly figures, behind this same interface.
 */
public interface SolarResource {

    /** Values for one place. */
    SolarPoint at(double lat, double lon);

    /** One layer's yearly value, used to paint the map. */
    double value(SolarLayer layer, double lat, double lon);

    /** Short name of the data source, shown to the user as attribution. */
    String source();

    /** True while the numbers are placeholders, so the app can say so. */
    boolean isExample();

    /**
     * An upright panel (tilt 90°) facing {@code aspect} (PVGIS: 0 south, 90 west, −90 east, 180 north), as on
     * a balcony; null when it cannot be worked out now (PVGIS off or unreachable).
     */
    default SolarPoint upright(double lat, double lon, int aspect) {
        return null;
    }

    /**
     * The share of each month's light on a level surface that comes diffuse from the sky, not straight
     * from the sun (PVGIS Kd), January first; null when it cannot be worked out now.
     */
    default double[] diffuseShare(double lat, double lon) {
        return null;
    }
}
