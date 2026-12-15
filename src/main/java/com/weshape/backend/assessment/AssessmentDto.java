package com.weshape.backend.assessment;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A saved assessment: the list shows it without the answers, one assessment with them. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AssessmentDto(
        String reportNumber,
        String name,
        Instant createdAt,
        LocalDate madeOn,
        LocalDate startedOn,
        LocalDate validUntil,
        LocalDate generatedOn,
        LocalDate regenerableUntil,
        String language,
        String country,
        String unitSystem,
        String currency,
        double latitude,
        double longitude,
        String address,
        List<String> flags,
        String tier,
        boolean regenerable,
        JsonNode answers) {

    static AssessmentDto of(Assessment a, JsonNode answers) {
        List<String> flags = a.getFlags().isEmpty() ? List.of() : List.of(a.getFlags().split(","));
        return new AssessmentDto(a.getReportNumber(), a.getName(), a.getCreatedAt(), a.getMadeOn(), a.getStartedOn(), a.getValidUntil(),
                a.getGeneratedOn(), a.getRegenerableUntil(),
                a.getLanguage(), a.getCountry(), a.getUnitSystem().name(), a.getCurrency(),
                a.getLatitude(), a.getLongitude(), a.getAddress(), flags,
                a.getTier(), ReportTier.PREMIUM2.name().equals(a.getTier()), answers);
    }
}
