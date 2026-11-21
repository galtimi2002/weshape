package com.weshape.backend.dto;

import com.weshape.backend.model.ThemeMode;

/**
 * Any field may be left out; only what is sent changes.
 * unitSystem: METRIC or US, or AUTO to go back to the usual units in the person's country.
 */
public record UpdatePreferencesRequest(
        String preferredLanguage,
        ThemeMode themeMode,
        String unitSystem
) {
}
