package com.weshape.backend.report;

import com.weshape.backend.security.AppPrincipal;

import java.time.LocalDate;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @Operation(summary = "The report of one of the signed-in person's assessments, as PDF (the kept one once made)")
    // No "produces": an error then still comes back as the usual JSON.
    @GetMapping("/api/v1/assessments/{reportNumber}/report.pdf")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal AppPrincipal principal, @PathVariable String reportNumber,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate today) {
        // today: the person's own calendar day, so the report is dated by it, not by UTC (KAN-345).
        return pdfResponse(reportNumber, service.pdf(principal.userId(), reportNumber, today));
    }

    @Operation(summary = "Makes the report again with today's data and replaces the kept one (updated report only)")
    @PostMapping("/api/v1/assessments/{reportNumber}/report/regenerate")
    public ResponseEntity<byte[]> regenerate(@AuthenticationPrincipal AppPrincipal principal, @PathVariable String reportNumber,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate today) {
        return pdfResponse(reportNumber, service.regenerate(principal.userId(), reportNumber, today));
    }

    private static ResponseEntity<byte[]> pdfResponse(String reportNumber, byte[] pdf) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(reportNumber + ".pdf").build().toString())
                .body(pdf);
    }
}
