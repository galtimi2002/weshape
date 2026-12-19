package com.weshape.backend.alerts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.ServletException;
import java.sql.SQLException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;
import software.amazon.awssdk.core.exception.SdkClientException;

@DisplayName("Server error emails")
class ServerErrorAlertsTest {

    private static final String REPORT = "/api/v1/assessments/{reportNumber}/report.pdf";

    private final List<SimpleMailMessage> sent = new ArrayList<>();
    private final ServerErrorFilter filter;

    ServerErrorAlertsTest() {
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
        IncidentAlerts incidents = new IncidentAlerts(beans.getBeanProvider(JavaMailSender.class),
                "me@example.com", "timea@weshapeenergy.com", Clock.systemUTC());
        filter = new ServerErrorFilter(new ServerErrorAlerts(incidents));
    }

    @Test
    @DisplayName("each kind of trouble is told apart")
    void kinds() {
        SQLException refused = new SQLException("Connection refused", "08001");
        assertThat(ServerErrorAlerts.classify(new CannotGetJdbcConnectionException("no", refused), "/api/v1/me"))
                .isEqualTo(ServerErrorAlerts.Kind.DATABASE);
        assertThat(ServerErrorAlerts.classify(new RuntimeException("wrapped", refused), "/api/v1/me"))
                .isEqualTo(ServerErrorAlerts.Kind.DATABASE);
        assertThat(ServerErrorAlerts.classify(new RuntimeException(new SQLException(
                "ERROR: Your account or project has exceeded the compute time quota. Upgrade your plan to increase limits.",
                "XX000")), "/api/v1/me"))
                .isEqualTo(ServerErrorAlerts.Kind.DATABASE_QUOTA);
        assertThat(ServerErrorAlerts.classify(SdkClientException.create("R2 down"), REPORT))
                .isEqualTo(ServerErrorAlerts.Kind.R2_REPORTS);
        assertThat(ServerErrorAlerts.classify(SdkClientException.create("R2 down"), "/api/v1/wind/tiles/{z}/{x}/{y}"))
                .isEqualTo(ServerErrorAlerts.Kind.R2);
        assertThat(ServerErrorAlerts.classify(new IllegalStateException("bad page"), REPORT))
                .isEqualTo(ServerErrorAlerts.Kind.REPORT);
        assertThat(ServerErrorAlerts.classify(new IllegalStateException("bug"), "/api/v1/me"))
                .isEqualTo(ServerErrorAlerts.Kind.OTHER);
        assertThat(ServerErrorAlerts.classify(null, "/api/v1/me")).isEqualTo(ServerErrorAlerts.Kind.OTHER);
    }

    @Test
    @DisplayName("a 500 with its error sends one email, to the address set, with the endpoint, not the report number")
    void serverError() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/assessments/WSE-2026-12-00001/report.pdf");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                req.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, REPORT);
                ServerErrorAlerts.remember(request, new IllegalStateException("PDF could not be laid out"));
                ((MockHttpServletResponse) res).setStatus(500);
            }
        });

        SimpleMailMessage mail = waitForOne();
        assertThat(mail.getTo()).containsExactly("timea@weshapeenergy.com");
        assertThat(mail.getSubject()).isEqualTo("[WeShapeEnergy] Egy riportot nem sikerült elkészíteni");
        assertThat(mail.getText()).contains("GET " + REPORT + " (HTTP 500)")
                .contains("PDF could not be laid out")
                .doesNotContain("WSE-2026-12-00001");
    }

    @Test
    @DisplayName("an error escaping everything is emailed and still thrown")
    void escaping() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/me");
        assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res)
                    throws ServletException {
                throw new ServletException(new CannotGetJdbcConnectionException("no connection"));
            }
        })).isInstanceOf(ServletException.class);

        assertThat(waitForOne().getSubject()).isEqualTo("[WeShapeEnergy] Az adatbázis nem érhető el");
    }

    @Test
    @DisplayName("no email for answers that are not a 500 (503 on purpose, 404, 200)")
    void notServerErrors() throws Exception {
        for (int status : new int[] {200, 404, 503}) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/places/search"), response, new MockFilterChain() {
                @Override
                public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                    ((MockHttpServletResponse) res).setStatus(status);
                }
            });
        }
        Thread.sleep(200);
        assertThat(sent).isEmpty();
    }

    private SimpleMailMessage waitForOne() throws InterruptedException {
        for (int i = 0; i < 50 && sent.isEmpty(); i++) Thread.sleep(20);
        synchronized (sent) {
            assertThat(sent).hasSize(1);
            return sent.get(0);
        }
    }
}
