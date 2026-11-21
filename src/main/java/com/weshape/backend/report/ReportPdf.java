package com.weshape.backend.report;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * XHTML to PDF with openhtmltopdf (pure Java, PDFBox; small enough for the 512 MB server). The fonts
 * travel with the backend, so the PDF looks the same everywhere: Inter (SIL Open Font License 1.1)
 * and DejaVu Sans Mono for the coordinates (resources/report/fonts, licences there).
 */
public final class ReportPdf {

    private static final byte[][] INTER = {
            ReportHtml.resource("report/fonts/Inter-Regular.ttf"),
            ReportHtml.resource("report/fonts/Inter-SemiBold.ttf"),
            ReportHtml.resource("report/fonts/Inter-Bold.ttf"),
            ReportHtml.resource("report/fonts/Inter-ExtraBold.ttf")};
    private static final int[] WEIGHTS = {400, 600, 700, 800};
    private static final byte[] MONO = ReportHtml.resource("report/fonts/DejaVuSansMono.ttf");

    private static final String BASE = String.valueOf(ReportPdf.class.getResource("/report/"));

    private ReportPdf() {
    }

    public static byte[] render(String xhtml) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(256 * 1024);
        try {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            for (int i = 0; i < INTER.length; i++) {
                byte[] font = INTER[i];
                builder.useFont(() -> new ByteArrayInputStream(font), "Inter", WEIGHTS[i], FontStyle.NORMAL, true);
            }
            builder.useFont(() -> new ByteArrayInputStream(MONO), "DejaVu Sans Mono", 400, FontStyle.NORMAL, true);
            // Everything is inside the page (the logo as a data URI); the base is only there to be one.
            builder.withHtmlContent(xhtml, BASE);
            builder.toStream(out);
            builder.run();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
