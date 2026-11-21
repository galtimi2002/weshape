package com.weshape.backend.model;

/** How the app shows lengths, areas and temperatures. Null on a user: the usual units in their country. */
public enum UnitSystem {
    METRIC,
    /** US customary: feet, miles, square feet, °F, cords, therms. */
    US
}
