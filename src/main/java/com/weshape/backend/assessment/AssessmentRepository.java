package com.weshape.backend.assessment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentRepository extends JpaRepository<Assessment, UUID> {

    List<Assessment> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Assessment> findByReportNumberAndUserId(String reportNumber, UUID userId);

    /** The highest number of the day so far (null: none yet), for the next report number. */
    @Query("select max(a.dayNumber) from Assessment a where a.madeOn = :day")
    Integer maxDayNumber(@Param("day") LocalDate day);
}
