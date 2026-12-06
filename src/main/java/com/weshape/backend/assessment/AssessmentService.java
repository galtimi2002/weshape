package com.weshape.backend.assessment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weshape.backend.exception.NotFoundException;
import com.weshape.backend.exception.ValidationException;
import com.weshape.backend.i18n.SupportedLanguages;
import com.weshape.backend.model.UnitSystem;
import com.weshape.backend.model.User;
import com.weshape.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** Checks and keeps finished assessments; each one gets its report number and dates. */
@Service
public class AssessmentService {

    private static final Logger log = LoggerFactory.getLogger(AssessmentService.class);

    /** The answers of one home are a few kilobytes; far more is not an assessment. */
    static final int MAX_ANSWERS_CHARS = 200_000;

    /** Two people finishing in the same moment can pick the same next number; then the next is tried. */
    private static final int NUMBER_ATTEMPTS = 5;

    private final AssessmentRepository repository;
    private final UserRepository users;
    private final ObjectMapper mapper;
    private final Supplier<LocalDateTime> nowUtc;

    @Autowired
    public AssessmentService(AssessmentRepository repository, UserRepository users, ObjectMapper mapper) {
        this(repository, users, mapper, () -> LocalDateTime.now(ZoneOffset.UTC));
    }

    AssessmentService(AssessmentRepository repository, UserRepository users, ObjectMapper mapper,
                      Supplier<LocalDateTime> nowUtc) {
        this.repository = repository;
        this.users = users;
        this.mapper = mapper;
        this.nowUtc = nowUtc;
    }

    public AssessmentDto submit(UUID userId, SubmitAssessmentRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        String language = request.language().toLowerCase(Locale.ROOT);
        if (!SupportedLanguages.isSupported(language)) errors.put("language", "not supported");
        String country = request.country().toUpperCase(Locale.ROOT);
        if (!SupportedLanguages.isCountry(country)) errors.put("country", "unknown country");
        UnitSystem units = null;
        try {
            units = UnitSystem.valueOf(request.unitSystem().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            errors.put("unitSystem", "METRIC or US");
        }
        String currency = request.currency().toUpperCase(Locale.ROOT);
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException e) {
            errors.put("currency", "unknown currency");
        }
        String json = write(request.answers());
        if (json.length() > MAX_ANSWERS_CHARS) errors.put("answers", "too long");

        AnswersCheck.Result check = units == null ? null : AnswersCheck.check(request.answers(), units);
        if (check != null) check.errors().forEach((k, v) -> errors.putIfAbsent("answers." + k, v));
        if (!errors.isEmpty()) {
            // The app holds people back until a page is answered: this is a fault in the app.
            log.warn("Assessment refused for user {}: {}", userId, errors);
            throw new ValidationException("The assessment is not complete", errors);
        }

        LocalDateTime now = nowUtc.get().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime madeAt = madeAt(request, now);
        LocalDate madeOn = madeAt.toLocalDate();
        JsonNode place = request.answers().get("place");
        String placeCountry = placeCountry(place, country);
        User user = users.findById(userId).orElse(null);
        String initials = user == null ? "XX" : ReportNumbers.initials(user.getLastName(), user.getFirstName());
        ReportTier tier = ReportTier.PREMIUM; // every report is the full one until the free report exists
        for (int attempt = 1; ; attempt++) {
            Assessment a = new Assessment();
            a.setUserId(userId);
            int dayNumber = nextDayNumber(madeOn);
            a.setReportNumber(ReportNumbers.of(madeAt, dayNumber, initials, placeCountry, tier));
            a.setDayNumber(dayNumber);
            a.setMadeAt(madeAt);
            a.setTier(tier.name());
            a.setMadeOn(madeOn);
            a.setStartedOn(ReportDates.startedOn(request.startedOn(), madeOn));
            a.setValidUntil(ReportDates.validUntil(madeOn));
            a.setLanguage(language);
            a.setCountry(country);
            a.setUnitSystem(units);
            a.setCurrency(currency);
            a.setLatitude(place.get("lat").asDouble());
            a.setLongitude(place.get("lon").asDouble());
            a.setAddress(request.address() == null ? "" : request.address().strip());
            a.setAnswers(json);
            a.setFlags(String.join(",", check.flags()));
            try {
                return AssessmentDto.of(repository.saveAndFlush(a), null);
            } catch (DataIntegrityViolationException e) {
                if (attempt >= NUMBER_ATTEMPTS) throw e;
                log.debug("Report number {} taken meanwhile, trying the next", a.getReportNumber());
            }
        }
    }

    public List<AssessmentDto> list(UUID userId) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId).stream().map(a -> AssessmentDto.of(a, null)).toList();
    }

    /** One of the person's own assessments, with its answers; someone else's is "not found". */
    public AssessmentDto get(UUID userId, String reportNumber) {
        Assessment a = repository.findByReportNumberAndUserId(reportNumber, userId)
                .orElseThrow(() -> new NotFoundException("No assessment " + reportNumber));
        try {
            return AssessmentDto.of(a, mapper.readTree(a.getAnswers()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Saved answers are not JSON: " + reportNumber, e);
        }
    }

    private int nextDayNumber(LocalDate madeOn) {
        Integer last = repository.maxDayNumber(madeOn);
        return last == null ? 1 : last + 1;
    }

    /**
     * The person's wall-clock time as the app sends it, if its day is within a day of today in UTC
     * (their time zone); otherwise their calendar day (madeOn, same check) with the time in UTC.
     */
    static LocalDateTime madeAt(SubmitAssessmentRequest request, LocalDateTime nowUtc) {
        LocalDate today = nowUtc.toLocalDate();
        LocalDateTime sent = request.madeAt();
        if (sent != null && ReportDates.madeOn(sent.toLocalDate(), today).equals(sent.toLocalDate())) {
            return sent.truncatedTo(ChronoUnit.SECONDS);
        }
        return ReportDates.madeOn(request.madeOn(), today).atTime(nowUtc.toLocalTime());
    }

    /** The country of the place assessed, as the app found it; the report's country when not known. */
    static String placeCountry(JsonNode place, String reportCountry) {
        JsonNode c = place == null ? null : place.get("country");
        if (c != null && c.isTextual()) {
            String code = c.asText().strip().toUpperCase(Locale.ROOT);
            if (SupportedLanguages.isCountry(code)) return code;
        }
        return reportCountry;
    }

    private String write(JsonNode answers) {
        try {
            return mapper.writeValueAsString(answers);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
