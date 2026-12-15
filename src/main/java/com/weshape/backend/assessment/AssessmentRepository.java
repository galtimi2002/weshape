package com.weshape.backend.assessment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentRepository extends JpaRepository<Assessment, UUID> {

    List<Assessment> findByUserIdOrderByCreatedAtDesc(UUID userId);

    /** One page of the person's assessments. */
    Page<Assessment> findByUserId(UUID userId, Pageable pageable);

    /**
     * One page of the person's assessments whose report number or name holds [pattern] (lower case, with
     * {@code %} round it; {@code !} escapes a {@code %}, {@code _} or {@code !} typed by the person).
     */
    @Query("select a from Assessment a where a.userId = :userId and "
            + "(lower(a.reportNumber) like :pattern escape '!' or lower(coalesce(a.name, '')) like :pattern escape '!')")
    Page<Assessment> search(@Param("userId") UUID userId, @Param("pattern") String pattern, Pageable pageable);

    Optional<Assessment> findByReportNumberAndUserId(String reportNumber, UUID userId);

    /** The highest number of the day so far (null: none yet), for the next report number. */
    @Query("select max(a.dayNumber) from Assessment a where a.madeOn = :day")
    Integer maxDayNumber(@Param("day") LocalDate day);
}
