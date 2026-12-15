package com.weshape.backend.assessment;

import com.weshape.backend.security.AppPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/v1/assessments")
public class AssessmentController {

    private final AssessmentService service;

    public AssessmentController(AssessmentService service) {
        this.service = service;
    }

    @Operation(summary = "Send a finished assessment: it is checked, kept, and gets its report number and dates")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AssessmentDto submit(@AuthenticationPrincipal AppPrincipal principal,
                                @Valid @RequestBody SubmitAssessmentRequest request) {
        return service.submit(principal.userId(), request);
    }

    @Operation(summary = "One page (at most 20) of the signed-in person's assessments, newest first, without the answers; "
            + "q keeps those whose report number or name holds it")
    @GetMapping
    public AssessmentPage list(@AuthenticationPrincipal AppPrincipal principal,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(required = false) String q) {
        return service.list(principal.userId(), page, q);
    }

    /** The new name; blank takes the name away. */
    public record RenameRequest(String name) {
    }

    @Operation(summary = "Gives one of the signed-in person's assessments a name (at most 60 characters), or takes it away")
    @PutMapping("/{reportNumber}/name")
    public AssessmentDto rename(@AuthenticationPrincipal AppPrincipal principal, @PathVariable String reportNumber,
                                @RequestBody RenameRequest request) {
        return service.rename(principal.userId(), reportNumber, request.name());
    }

    @Operation(summary = "One of the signed-in person's assessments, with its answers")
    @GetMapping("/{reportNumber}")
    public AssessmentDto get(@AuthenticationPrincipal AppPrincipal principal, @PathVariable String reportNumber) {
        return service.get(principal.userId(), reportNumber);
    }
}
