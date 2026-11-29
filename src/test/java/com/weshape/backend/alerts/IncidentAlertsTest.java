package com.weshape.backend.alerts;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

@DisplayName("Incident emails")
class IncidentAlertsTest {

    /** A clock that can be moved forward. */
    static class Moving extends Clock {
        Instant now = Instant.parse("2026-11-29T15:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    @DisplayName("one email per kind of incident every few hours, to the address set, with the subject")
    void throttled() throws Exception {
        List<SimpleMailMessage> sent = new ArrayList<>();
        JavaMailSender fake = new JavaMailSenderImpl() {
            @Override
            public void send(SimpleMailMessage message) {
                synchronized (sent) {
                    sent.add(message);
                }
            }
        };
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("mail", fake);
        Moving clock = new Moving();
        IncidentAlerts alerts = new IncidentAlerts(beans.getBeanProvider(JavaMailSender.class), "me@example.com", "", clock);

        assertThat(alerts.report("geoapify-limit", "Address search limit reached", "body")).isTrue();
        assertThat(alerts.report("geoapify-limit", "Address search limit reached", "body")).isFalse();
        assertThat(alerts.report("geoapify-key", "Address search key not accepted", "body")).isTrue();
        clock.now = clock.now.plus(IncidentAlerts.QUIET).plus(Duration.ofMinutes(1));
        assertThat(alerts.report("geoapify-limit", "Address search limit reached", "body")).isTrue();

        for (int i = 0; i < 50 && sent.size() < 3; i++) Thread.sleep(20);
        assertThat(sent).hasSize(3);
        assertThat(sent.get(0).getTo()).containsExactly("me@example.com");
        assertThat(sent.get(0).getSubject()).isEqualTo("[WeShapeEnergy] Address search limit reached");
    }

    @Test
    @DisplayName("without mail settings: only logged, never an error")
    void noMail() {
        assertThat(IncidentAlerts.none().report("x", "Subject", "body")).isFalse();
    }
}
