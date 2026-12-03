package com.weshape.backend.installers;

/**
 * The systems an installer can put in: the report's options (calc.Eligibility.Option) without clean
 * cooking, which is bought in a shop, not installed by a company (Gál Timea, 2026-11-30).
 */
public enum InstallerSystem {
    ROOFTOP_PV, PLUG_IN_PV, BATTERY, SOLAR_WATER_HEATER, AIR_HEAT_PUMP, GROUND_HEAT_PUMP,
    SMALL_WIND, MICRO_HYDRO, LOG_BOILER, PELLET_BOILER, BIOGAS
}
