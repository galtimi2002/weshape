package com.weshape.backend.alerts;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Tells the team by email when something needs them (Gál Timea, 2026-11-29: e.g. "Address search
 * limit reached"). Each kind of incident is sent at most once an hour (Gál Timea, 2026-12-19), so a busy hour
 * gives one email, not thousands. Without mail settings it is only logged.
 */
@Service
public class IncidentAlerts {

    private static final Logger log = LoggerFactory.getLogger(IncidentAlerts.class);

    /** The same kind of incident is emailed again only after this. */
    static final Duration QUIET = Duration.ofHours(2);

    private final ObjectProvider<JavaMailSender> mail;
    private final String from;
    private final String to;
    private final Clock clock;
    private final Map<String, Instant> lastSent = new ConcurrentHashMap<>();
    private final ExecutorService sender = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "incident-alerts");
        t.setDaemon(true);
        return t;
    });

    @Autowired
    public IncidentAlerts(ObjectProvider<JavaMailSender> mail,
                          @Value("${spring.mail.username:}") String from,
                          @Value("${weshape.alerts.to:}") String to) {
        this(mail, from, to, Clock.systemUTC());
    }

    IncidentAlerts(ObjectProvider<JavaMailSender> mail, String from, String to, Clock clock) {
        this.mail = mail;
        this.from = from == null ? "" : from.trim();
        this.to = to == null || to.isBlank() ? this.from : to.trim();
        this.clock = clock;
    }

    /** No email at all: for tests and tools. */
    public static IncidentAlerts none() {
        return new IncidentAlerts(null, "", "", Clock.systemUTC());
    }

    /**
     * Reports an incident. Returns true when an email goes out now (false: sent recently for
     * this [kind], or mail is not set up).
     */
    public boolean report(String kind, String subject, String body) {
        Instant now = clock.instant();
        Instant last = lastSent.get(kind);
        if (last != null && Duration.between(last, now).compareTo(QUIET) < 0) return false;
        lastSent.put(kind, now);
        log.warn("Incident {}: {}", kind, subject);
        JavaMailSender sender = mail == null ? null : mail.getIfAvailable();
        if (sender == null || from.isEmpty() || to.isEmpty()) return false;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject("[WeShapeEnergy] " + subject);
        String when = java.time.format.DateTimeFormatter.ofPattern("yyyy.MM.dd. HH:mm")
                .format(now.atZone(java.time.ZoneId.of("Europe/Bucharest")));
        message.setText(body + "\n\nIdőpont: " + when + " (bukaresti idő)\n"
                + "Ugyanerről legfeljebb " + QUIET.toHours() + " óránként kapsz újabb levelet.\n\n"
                + "-- WeShapeEnergy backend");
        this.sender.submit(() -> {
            try {
                sender.send(message);
            } catch (RuntimeException e) {
                log.warn("Incident email could not be sent: {}", e.getMessage());
            }
        });
        return true;
    }
}
