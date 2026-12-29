package com.claimflow.hospital;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/hospital/v1/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final FaultInjector faultInjector;

    public DocumentController(DocumentService documentService, FaultInjector faultInjector) {
        this.documentService = documentService;
        this.faultInjector = faultInjector;
    }

    @PostMapping
    public IssuedDocument request(@RequestHeader("X-Request-Id") @NotBlank @Size(max = 100) String requestId,
                                  @Valid @RequestBody DocumentRequest request) {
        faultInjector.maybeFail();
        IssuedDocument document = documentService.issue(requestId, request);
        faultInjector.maybeDelay();
        return document;
    }

    @ExceptionHandler(HospitalUnavailableException.class)
    ProblemDetail handleUnavailable(HospitalUnavailableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }

    @ExceptionHandler(RequestIdReusedException.class)
    ProblemDetail handleRequestIdReused(RequestIdReusedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }
}
