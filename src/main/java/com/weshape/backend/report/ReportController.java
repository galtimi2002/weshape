package com.weshape.backend.report;

import com.weshape.backend.security.AppPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @Operation(summary = "The report of one of the signed-in person's assessments, as PDF")
    // No "produces": an error then still comes back as the usual JSON.
    @GetMapping("/api/v1/assessments/{reportNumber}/report.pdf")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal AppPrincipal principal, @PathVariable String reportNumber) {
        byte[] pdf = service.pdf(principal.userId(), reportNumber);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("WeShape-Energy-" + reportNumber + ".pdf").build().toString())
                .body(pdf);
    }
}
