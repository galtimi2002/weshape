package com.weshape.backend.assessment;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A finished assessment as the app sends it.
 *
 * @param language   the language the report is written in (ISO 639-1)
 * @param country    the country whose formats and currency the report uses (ISO 3166-1 alpha-2)
 * @param unitSystem METRIC or US, the units the assessment was answered in
 * @param currency   ISO 4217, the currency the bills were given in
 * @param madeOn     the person's calendar day when sending (their time zone); optional
 * @param startedOn  the person's calendar day when they started the assessment; optional
 * @param madeAt     the person's wall-clock time when sending, without time zone (2026-12-06T13:10:45);
 *                   optional, it gives the date and time in the report number
 * @param address    the place as the app names it ("Strada X 29, Cluj-Napoca"); optional
 * @param answers    every answer, exactly as the app keeps them
 * @param tier       the report type picked for testing until payment exists: FREE, PREMIUM1 or PREMIUM2
 */
public record SubmitAssessmentRequest(
        @NotBlank @Size(max = 8) String language,
        @NotBlank @Size(min = 2, max = 2) String country,
        @NotBlank String unitSystem,
        @NotBlank @Size(min = 3, max = 3) String currency,
        LocalDate madeOn,
        LocalDate startedOn,
        LocalDateTime madeAt,
        @Size(max = 400) String address,
        @NotNull JsonNode answers,
        @NotBlank String tier) {
}
