package com.weshape.backend.alerts;

import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.servlet.HandlerMapping;
import software.amazon.awssdk.core.exception.SdkException;

/**
 * Emails the team when a person got a server error (HTTP 500), saying what kind of trouble it was:
 * the database out of reach, the Neon monthly allowance used up, Cloudflare R2, a report that could
 * not be made, or anything else unexpected (Gál Timea, 2026-12-19).
 *
 * <p>Nothing here polls the database: a check every few minutes would keep the Neon compute awake
 * around the clock. A database outage is noticed when a real request runs into it.
 *
 * <p>The error behind a 500 is left on the request ({@link #remember}) by whoever answered with it;
 * {@link ServerErrorFilter} sends the email once the request is done.
 */
@Service
public class ServerErrorAlerts {

    /** Request attribute holding the error behind a 500. */
    public static final String ERROR_ATTRIBUTE = ServerErrorAlerts.class.getName() + ".error";

    private static final int MAX_TEXT = 600;
    private static final int MAX_FRAMES = 8;

    /** The kinds of trouble, each emailed at most once an hour (see {@link IncidentAlerts}). */
    enum Kind {
        DATABASE_QUOTA("Elfogyott a Neon havi kerete, az adatbázis leállt",
                "A Neon a havi compute keret elfogyása miatt felfüggesztette az adatbázist. Ami adatbázist "
                        + "használ (profil, mentett felmérések, riportok), nem működik a következő számlázási "
                        + "hónapig.\n\nTeendő: Neon Console → weshape projekt. Vagy upgrade a Launch csomagra "
                        + "(azonnal újraindul), vagy a hónap elején magától újraindul."),
        DATABASE("Az adatbázis nem érhető el",
                "A backend nem tudott kapcsolódni az adatbázishoz (Neon).\n\nTeendő: nézd meg a Neon Console-ban "
                        + "a weshape projektet (compute állapota, limitek), a https://neonstatus.com oldalt, és a "
                        + "Renderen a DATABASE_URL értékét."),
        R2_REPORTS("A riportok tárolása (Cloudflare R2) hibára futott",
                "Egy riport mentése vagy betöltése a Cloudflare R2-ből nem sikerült, így a felhasználó nem "
                        + "kapta meg a riportját.\n\nTeendő: Cloudflare → R2 → weshape-reports bucket, a "
                        + "Renderen az R2_* beállítások (kulcs lejárt?), és a https://www.cloudflarestatus.com oldal."),
        R2("A Cloudflare R2 tárhely hibára futott",
                "A térképadatok olvasása a Cloudflare R2-ből nem sikerült.\n\nTeendő: Cloudflare → R2, a "
                        + "Renderen a WIND_R2_* beállítások, és a https://www.cloudflarestatus.com oldal."),
        REPORT("Egy riportot nem sikerült elkészíteni",
                "A riport elkészítése hibára futott, a felhasználó nem kapta meg a PDF-et.\n\nTeendő: a Render "
                        + "logjaiban a teljes hiba látszik (keresd a riportszámot vagy az időpontot)."),
        OTHER("Hiba a felhasználónál (500)",
                "A felhasználó \"Something went wrong\" hibát kapott.\n\nTeendő: a Render logjaiban a teljes "
                        + "hiba látszik az alábbi időpontnál.");

        final String subject;
        final String advice;

        Kind(String subject, String advice) {
            this.subject = subject;
            this.advice = advice;
        }
    }

    private final IncidentAlerts alerts;

    public ServerErrorAlerts(IncidentAlerts alerts) {
        this.alerts = alerts;
    }

    /** Leaves the error behind a 500 on the request, for the email sent once the request is done. */
    public static void remember(HttpServletRequest request, Throwable error) {
        if (request != null && error != null) request.setAttribute(ERROR_ATTRIBUTE, error);
    }

    /**
     * Emails about a request that ended in a server error. Returns true when an email goes out now.
     *
     * @param error the error behind it, or null when not known
     */
    public boolean report(HttpServletRequest request, int status, Throwable error) {
        String route = route(request);
        Kind kind = classify(error, route);
        // One email per kind; for the rest, one per error type and endpoint, so two different bugs
        // are both told, but the same bug hit a thousand times is told once.
        String key = kind == Kind.OTHER
                ? "server-error:" + (error == null ? "status-" + status : error.getClass().getName()) + ":" + route
                : "server-error:" + kind.name();
        return alerts.report(key, kind.subject, body(kind, request.getMethod(), route, status, error));
    }

    /** The endpoint as mapped (e.g. /api/v1/assessments/{reportNumber}/report.pdf), else the path. */
    static String route(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return pattern != null ? pattern.toString() : request.getRequestURI();
    }

    static Kind classify(Throwable error, String route) {
        boolean report = route != null && route.contains("/report");
        if (error != null) {
            for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
                String message = t.getMessage() == null ? "" : t.getMessage().toLowerCase();
                // What Neon answers once the Free plan's monthly allowance is used up.
                if (message.contains("compute time quota") || message.contains("data transfer quota")) {
                    return Kind.DATABASE_QUOTA;
                }
            }
            for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
                if (databaseOutOfReach(t)) return Kind.DATABASE;
            }
            for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
                if (t instanceof SdkException) return report ? Kind.R2_REPORTS : Kind.R2;
            }
        }
        return report ? Kind.REPORT : Kind.OTHER;
    }

    private static boolean databaseOutOfReach(Throwable t) {
        if (t instanceof CannotGetJdbcConnectionException
                || t instanceof CannotCreateTransactionException
                || t instanceof DataAccessResourceFailureException
                || t instanceof SQLTransientConnectionException) {
            return true;
        }
        if (t instanceof SQLException sql && sql.getSQLState() != null) {
            String state = sql.getSQLState();
            // 08: connection exceptions; 57P: the server shut down or is starting (PostgreSQL error codes).
            return state.startsWith("08") || state.startsWith("57P");
        }
        return false;
    }

    private static String body(Kind kind, String method, String route, int status, Throwable error) {
        StringBuilder b = new StringBuilder(kind.advice).append("\n\n");
        b.append("Kérés: ").append(method).append(' ').append(route).append(" (HTTP ").append(status).append(")\n");
        if (error == null) {
            b.append("A hiba oka nem ismert (lásd a Render logjait).\n");
            return b.toString();
        }
        b.append("Hiba: ").append(describe(error)).append('\n');
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        if (root != error) b.append("Eredeti ok: ").append(describe(root)).append('\n');
        String frames = Arrays.stream(root.getStackTrace())
                .limit(MAX_FRAMES)
                .map(f -> "    at " + f)
                .collect(Collectors.joining("\n"));
        if (!frames.isEmpty()) b.append('\n').append(frames).append('\n');
        return b.toString();
    }

    private static String describe(Throwable t) {
        String text = t.getClass().getName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
        return text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) + "…" : text;
    }
}
