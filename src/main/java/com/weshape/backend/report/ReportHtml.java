package com.weshape.backend.report;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;

import static com.weshape.backend.report.ReportFormat.esc;

/**
 * The frame of every report page, as agreed with Gál Timea from the prototype (pages 9–13): the logo, the
 * address and coordinates at the top; "Made", "Valid until" and the page number at the bottom; the
 * WeShape Energy watermark across the page. XHTML and CSS 2.1 for openhtmltopdf ({@link ReportPdf}):
 * tables instead of flex or grid, the header and footer as running elements.
 */
public final class ReportHtml {

    static final String NAVY = "#1E3A6E";
    static final String GREEN = "#2E8B57";
    static final String MUTED = "#5B6577";
    static final String LINE = "#E3E7EE";
    /** The watermark: the green at about 6% on white, drawn under the text. */
    static final String WATERMARK = "#F1F8F4";

    static final String LOGO = "data:image/png;base64," + Base64.getEncoder().encodeToString(resource("report/logo.png"));

    /** What the header and footer say. */
    public record Frame(String reportNumber, String address, double latitude, double longitude,
                        LocalDate madeOn, LocalDate validUntil) {
    }

    private ReportHtml() {
    }

    /**
     * Put before a page's content: it goes on under the one before when at least half a page is still free, otherwise
     * on a new page (Gál Timea, 2026-12-05: no half-empty pages, but no title squeezed in at the bottom either; only
     * each ranked option always starts a new page). The half page is an empty block that may not be split
     * ({@code .gate}, 121 mm: half of the 243 mm an A4 page leaves inside the report margins of 34 and 20 mm): when it
     * does not fit, it moves to the next page and the content goes with it.
     */
    public static final String FLOW = "<!--flow-->";

    /** A whole report: each page's content starts on a new page, unless it begins with {@link #FLOW}. */
    public static String document(Frame frame, ReportFormat f, List<String> pages) {
        StringBuilder b = new StringBuilder(32_000);
        b.append("<!DOCTYPE html>\n<html lang=\"en\"><head><meta charset=\"UTF-8\"/>")
                .append("<title>WeShape Energy report ").append(esc(frame.reportNumber())).append("</title>")
                .append("<meta name=\"author\" content=\"WeShape Energy\"/>")
                .append("<meta name=\"subject\" content=\"").append(esc(frame.address())).append("\"/>")
                .append("<style>").append(CSS).append("</style></head><body>");
        b.append(header(frame, f)).append(footer(frame, f));
        b.append("<div class=\"wm\">WeShape Energy</div>");
        for (int i = 0; i < pages.size(); i++) {
            String p = pages.get(i);
            String cls = i == 0 ? "page first" : p.startsWith(FLOW) ? "page flow" : "page";
            b.append("<div class=\"").append(cls).append("\">");
            if (cls.equals("page flow")) b.append("<div class=\"gate\"></div>");
            b.append(keepTables(p)).append("</div>");
        }
        return b.append("</body></html>").toString();
    }

    private static String header(Frame frame, ReportFormat f) {
        return "<div class=\"header\"><table class=\"frame\"><tr>"
                + "<td class=\"logo\"><img src=\"" + LOGO + "\" alt=\"WeShape Energy\"/></td>"
                + "<td class=\"who\"><b>" + esc(frame.reportNumber()) + "</b><br/>"
                + esc(frame.address()) + "<br/>"
                + "<span class=\"mono\">" + esc(f.coordinates(frame.latitude(), frame.longitude())) + "</span></td>"
                + "</tr></table></div>";
    }

    private static String footer(Frame frame, ReportFormat f) {
        return "<div class=\"footer\"><table class=\"frame\"><tr>"
                + "<td>Made: " + esc(f.date(frame.madeOn())) + "</td>"
                + "<td class=\"c\">Valid until: " + esc(f.date(frame.validUntil())) + "</td>"
                + "<td class=\"r\">Page <span class=\"pg\"></span> of <span class=\"pgs\"></span></td>"
                + "</tr></table></div>";
    }

    static final String CSS = """
            @page {
              size: A4;
              margin: 34mm 15mm 20mm 15mm;
              @top-center { content: element(header); vertical-align: bottom; }
              @bottom-center { content: element(footer); vertical-align: top; }
            }
            body { font-family: 'Inter'; color: #1F2A3D; font-size: 9.6px; line-height: 1.42; margin: 0; }
            .header { position: running(header); padding-bottom: 2.5mm; border-bottom: 1px solid LINE; }
            .footer { position: running(footer); padding-top: 2.5mm; border-top: 1px solid LINE; color: MUTED; font-size: 9.5px; }
            .pg::after { content: counter(page); }
            .pgs::after { content: counter(pages); }
            table.frame { width: 100%; border-collapse: collapse; }
            table.frame td { padding: 0; border: 0; vertical-align: middle; }
            .logo img { height: 13mm; }
            .who { text-align: right; font-size: 10.5px; color: MUTED; line-height: 1.35; }
            .who b { color: #3E4A60; white-space: nowrap; }
            .mono { font-family: 'DejaVu Sans Mono'; font-size: 9.5px; }
            .wm { position: fixed; z-index: -1; left: -25mm; top: 105mm; width: 230mm; text-align: center;
                  font-weight: 800; font-size: 118px; color: WATERMARK; letter-spacing: 2px;
                  transform: rotate(-55deg); transform-origin: 50% 50%; }
            .page { page-break-before: always; }
            .page.first { page-break-before: auto; }
            .page.flow { page-break-before: auto; margin-top: 9mm; }
            .gate { height: 121mm; margin-bottom: -121mm; page-break-inside: avoid; }
            .keep { page-break-inside: avoid; }
            table { page-break-inside: avoid; }
            h1 { page-break-after: avoid; }
            h1 { font-size: 22px; font-weight: 700; color: NAVY; margin: 0 0 1mm 0; }
            h2 { font-size: 12.5px; font-weight: 700; color: NAVY; margin: 5mm 0 1.5mm 0; page-break-after: avoid; }
            p { margin: 0 0 6px 0; }
            b { font-weight: 700; }
            .sub { color: MUTED; font-size: 10.5px; margin-bottom: 3mm; }
            .small { color: MUTED; font-size: 8.8px; margin: 3px 0 0 0; }
            .notes { margin-top: 2mm; }
            table.facts { width: 100%; border-collapse: collapse; }
            table.facts td.fact { width: 50%; vertical-align: top; border-bottom: 1px solid LINE;
                                  padding: 5px 9px 6px 0; font-size: 10.2px; }
            .fl { display: block; font-size: 8.3px; letter-spacing: 0.6px; color: MUTED; font-weight: 600; }
            .fl.dark { color: #111827; font-weight: 700; }
            .prio { color: GREEN; font-weight: 700; font-size: 10.8px; }
            table.data { width: 100%; border-collapse: collapse; }
            table.data th { text-align: left; font-size: 8.4px; font-weight: 600; color: MUTED; padding: 4px 6px;
                            border-bottom: 1.5px solid #CBD3DF; }
            table.data td { padding: 4px 6px; border-bottom: 1px solid LINE; vertical-align: top; }
            table.data tr { page-break-inside: avoid; }
            .r, table.data th.r { text-align: right; white-space: nowrap; }
            .c { text-align: center; }
            td.src { color: MUTED; font-size: 8.6px; }
            td.res { white-space: nowrap; }
            .ok { color: GREEN; font-weight: 600; }
            .maybe { color: #B7791F; font-weight: 600; }
            .bad { color: #C0432B; font-weight: 600; }
            .grey { color: MUTED; font-weight: 600; }
            .why { color: MUTED; font-size: 8.4px; white-space: normal; font-weight: 400; }
            .box { border: 1px solid LINE; border-radius: 6px; padding: 7px 10px; margin: 1mm 0 2mm 0; font-size: 9.6px;
                   background-color: #F7F9FC; }
            table.cmp td.lbl { color: MUTED; width: 22%; }
            table.cmp th.head { color: NAVY; font-size: 10px; font-weight: 700; width: 39%; }
            table.chart { width: 100%; border-collapse: collapse; margin-top: 2mm; }
            table.chart td.month { height: 112px; vertical-align: bottom; text-align: center; border-bottom: 1px solid #CBD3DF;
                                   padding: 0 2px; }
            .bar { display: inline-block; width: 36%; vertical-align: bottom; margin: 0 1px; }
            .s0 { background-color: GREEN; }
            .s1 { background-color: NAVY; }
            td.mname { text-align: center; font-size: 7.6px; color: MUTED; padding-top: 3px; }
            .key { display: inline-block; width: 10px; }
            tr.total td { background-color: #EEF7F1; border-top: 1.5px solid #CBD3DF; font-weight: 700; }
            table.rank { width: 100%; border-collapse: collapse; margin-top: 2mm; }
            table.rank td { border-bottom: 1px solid LINE; vertical-align: middle; }
            table.rank td.rname { width: 32%; padding: 5px 8px 5px 0; }
            table.rank td.rbar { width: 56%; padding: 5px 0; }
            table.rank td.rscore { width: 12%; text-align: right; font-weight: 700; padding: 5px 0 5px 6px; }
            table.stack { width: 100%; border-collapse: collapse; table-layout: fixed; }
            table.stack td { height: 13px; padding: 0; border: 0; }
            .lead { background-color: NAVY; color: #FFFFFF; border-radius: 6px; padding: 8px 12px; font-size: 10.2px;
                    margin: 2mm 0 3mm 0; }
            .rec { border: 1.5px solid GREEN; border-radius: 6px; padding: 8px 12px; background-color: #F3FAF5;
                   margin-bottom: 3mm; }
            .rec .fl { color: GREEN; }
            .recname { font-size: 17px; font-weight: 700; color: NAVY; margin: 1mm 0 0.5mm 0; }
            table.kpi { width: 100%; border-collapse: collapse; margin-top: 2mm; }
            table.kpi td { width: 25%; vertical-align: top; padding: 2px 8px 0 0; }
            .kv { font-size: 14px; font-weight: 700; color: NAVY; }
            ul.find { margin: 0; padding-left: 14px; }
            ul.find li { margin-bottom: 3px; }
            table.about { width: 100%; border-collapse: collapse; margin-top: 1mm; }
            table.about td { vertical-align: middle; font-size: 9.6px; padding: 0; }
            table.about td.alogo { width: 38mm; padding-right: 6mm; }
            table.about td.alogo img { height: 16mm; }
            .notice { border: 2px solid #C0432B; border-radius: 6px; padding: 8px 12px; margin-top: 6mm;
                      background-color: #FDF1EF; color: #8E2A1B; font-size: 9.6px; }
            .notice .ntitle { font-size: 12px; font-weight: 700; color: #C0432B; margin-bottom: 2mm; }
            .notice p { margin: 0 0 1.5mm 0; }
            """
            .replace("NAVY", NAVY).replace("GREEN", GREEN).replace("MUTED", MUTED)
            .replace("WATERMARK", WATERMARK).replace("LINE", LINE);

    /**
     * A table is never split over pages, and the title above it (h1 or h2, with any short lines between) goes with it
     * (Gál Timea, 2026-12-05): each such title and its table are wrapped in a block that may not be split.
     */
    static String keepTables(String html) {
        StringBuilder out = new StringBuilder(html.length() + 256);
        int from = 0;
        while (true) {
            int h = nextHeading(html, from);
            if (h < 0) break;
            int at = h;
            int end = -1;
            while (true) {
                at = skipSpace(html, at);
                if (html.startsWith("<h1", at) || html.startsWith("<h2", at)) {
                    at = closeOf(html, at, html.startsWith("<h1", at) ? "</h1>" : "</h2>");
                } else if (html.startsWith("<p", at) && !html.startsWith("<pre", at)) {
                    at = closeOf(html, at, "</p>");
                } else if (html.startsWith("<table", at)) {
                    end = tableEnd(html, at);
                    break;
                } else {
                    break;
                }
                if (at < 0) break;
            }
            if (end > 0) {
                out.append(html, from, h).append("<div class=\"keep\">").append(html, h, end).append("</div>");
                from = end;
            } else {
                int next = closeOf(html, h, html.startsWith("<h1", h) ? "</h1>" : "</h2>");
                if (next < 0) break;
                out.append(html, from, next);
                from = next;
            }
        }
        return out.append(html, from, html.length()).toString();
    }

    private static int nextHeading(String html, int from) {
        int a = html.indexOf("<h1", from), b = html.indexOf("<h2", from);
        return a < 0 ? b : b < 0 ? a : Math.min(a, b);
    }

    private static int skipSpace(String html, int at) {
        while (at < html.length() && Character.isWhitespace(html.charAt(at))) at++;
        return at;
    }

    /** Just after the closing tag, or -1. */
    private static int closeOf(String html, int at, String close) {
        int c = html.indexOf(close, at);
        return c < 0 ? -1 : c + close.length();
    }

    /** Just after the {@code </table>} that closes the table starting at {@code at}, tables inside counted; or -1. */
    private static int tableEnd(String html, int at) {
        int depth = 0, i = at;
        while (i < html.length()) {
            int open = html.indexOf("<table", i), close = html.indexOf("</table>", i);
            if (close < 0) return -1;
            if (open >= 0 && open < close) {
                depth++;
                i = open + 6;
            } else {
                depth--;
                i = close + 8;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    static byte[] resource(String path) {
        try (InputStream in = ReportHtml.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Missing " + path);
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
