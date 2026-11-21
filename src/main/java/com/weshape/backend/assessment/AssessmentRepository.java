package com.weshape.backend.assessment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentRepository extends JpaRepository<Assessment, UUID> {

    List<Assessment> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Assessment> findByReportNumberAndUserId(String reportNumber, UUID userId);

    /** The highest report number with this prefix (WSE-2026-11-), for the next one. */
    Optional<Assessment> findTopByReportNumberStartingWithOrderByReportNumberDesc(String prefix);
}
