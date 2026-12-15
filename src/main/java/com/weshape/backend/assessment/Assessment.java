package com.weshape.backend.assessment;

import com.weshape.backend.model.UnitSystem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** A finished assessment, as sent by the app, with its report number and dates. */
@Entity
@Table(name = "assessments")
@Getter
@Setter
public class Assessment {

    @Id
    private UUID id;

    @Column(name = "report_number", nullable = false, unique = true, length = 64, updatable = false)
    private String reportNumber;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "made_on", nullable = false)
    private LocalDate madeOn;

    /** The day the person started answering; null when the app did not send it. */
    @Column(name = "started_on")
    private LocalDate startedOn;

    /** The person's wall-clock time when sending; null for assessments numbered the old way. */
    @Column(name = "made_at")
    private LocalDateTime madeAt;

    /** The person's own name for the assessment (at most 60 characters); null when not given. */
    @Column(length = 60)
    private String name;

    /** The day the report was last made (first opened, or regenerated); null until it is first opened. */
    @Column(name = "generated_on")
    private LocalDate generatedOn;

    /** Updated report (PREMIUM2): the last day it may be regenerated, a year from buying it; else null. */
    @Column(name = "regenerable_until")
    private LocalDate regenerableUntil;

    /** The NNNNN of the report number, counting within [madeOn]. */
    @Column(name = "day_number")
    private Integer dayNumber;

    @Column(nullable = false, length = 16)
    private String tier = ReportTier.FREE.name();

    @Column(name = "valid_until", nullable = false)
    private LocalDate validUntil;

    @Column(nullable = false, length = 8)
    private String language;

    @Column(nullable = false, length = 2)
    private String country;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit_system", nullable = false, length = 8)
    private UnitSystem unitSystem;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(nullable = false, length = 400)
    private String address = "";

    /** The answers as JSON, exactly as sent. */
    @Column(nullable = false, columnDefinition = "text")
    private String answers;

    /** What the check noticed but let through, comma separated (e.g. LOW_ELECTRICITY). */
    @Column(nullable = false, length = 400)
    private String flags = "";

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
        if (createdAt == null) createdAt = Instant.now();
    }
}
