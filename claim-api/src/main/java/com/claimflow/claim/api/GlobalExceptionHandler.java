package com.claimflow.claim.api;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.claimflow.claim.exception.ApprovedAmountExceededException;
import com.claimflow.claim.exception.AgentTokenNotFoundException;
import com.claimflow.claim.exception.ClaimNotFoundException;
import com.claimflow.claim.exception.DailyClaimLimitExceededException;
import com.claimflow.claim.exception.DocumentNotAcceptedException;
import com.claimflow.claim.exception.IdempotencyKeyReusedException;
import com.claimflow.claim.exception.InvalidClaimStatusTransitionException;
import com.claimflow.claim.exception.OptimisticLockConflictException;
import com.claimflow.claim.exception.PolicyNotActiveException;
import com.claimflow.claim.exception.PolicyNotFoundException;
import com.claimflow.claim.exception.TooManyAgentTokensException;
import com.claimflow.claim.exception.TooManyDocumentsException;
import com.claimflow.common.response.ApiResponse;

/**
 * 모든 오류를 공통 응답 형식으로 바꾼다.
 * 잘못된 JSON, 없는 경로처럼 Spring MVC가 직접 던지는 예외는 부모 클래스가 상태 코드를 정해 주고,
 * 여기서는 본문만 공통 형식으로 바꾼다 (handleExceptionInternal).
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String DEFAULT_VALIDATION_MESSAGE = "요청 값이 올바르지 않습니다.";

    @ExceptionHandler(ClaimNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(ClaimNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, "CLAIM_NOT_FOUND", e);
    }

    @ExceptionHandler(PolicyNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handlePolicyNotFound(PolicyNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, "POLICY_NOT_FOUND", e);
    }

    @ExceptionHandler(PolicyNotActiveException.class)
    public ResponseEntity<ApiResponse<Void>> handlePolicyNotActive(PolicyNotActiveException e) {
        return respond(HttpStatus.UNPROCESSABLE_ENTITY, "POLICY_NOT_ACTIVE", e);
    }

    @ExceptionHandler(DailyClaimLimitExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleDailyLimit(DailyClaimLimitExceededException e) {
        return respond(HttpStatus.TOO_MANY_REQUESTS, "DAILY_CLAIM_LIMIT_EXCEEDED", e);
    }

    @ExceptionHandler(TooManyDocumentsException.class)
    public ResponseEntity<ApiResponse<Void>> handleTooManyDocuments(TooManyDocumentsException e) {
        return respond(HttpStatus.UNPROCESSABLE_ENTITY, "TOO_MANY_DOCUMENTS", e);
    }

    @ExceptionHandler(AgentTokenNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleAgentTokenNotFound(AgentTokenNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, "AGENT_TOKEN_NOT_FOUND", e);
    }

    @ExceptionHandler(TooManyAgentTokensException.class)
    public ResponseEntity<ApiResponse<Void>> handleTooManyAgentTokens(TooManyAgentTokensException e) {
        return respond(HttpStatus.UNPROCESSABLE_ENTITY, "TOO_MANY_AGENT_TOKENS", e);
    }

    @ExceptionHandler(ApprovedAmountExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleAmountExceeded(ApprovedAmountExceededException e) {
        return respond(HttpStatus.UNPROCESSABLE_ENTITY, "APPROVED_AMOUNT_EXCEEDED", e);
    }

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    public ResponseEntity<ApiResponse<Void>> handleIdempotencyKeyReused(IdempotencyKeyReusedException e) {
        return respond(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED", e);
    }

    @ExceptionHandler(InvalidClaimStatusTransitionException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidTransition(InvalidClaimStatusTransitionException e) {
        return respond(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION", e);
    }

    @ExceptionHandler(DocumentNotAcceptedException.class)
    public ResponseEntity<ApiResponse<Void>> handleDocumentNotAccepted(DocumentNotAcceptedException e) {
        return respond(HttpStatus.CONFLICT, "DOCUMENT_NOT_ACCEPTED", e);
    }

    @ExceptionHandler(OptimisticLockConflictException.class)
    public ResponseEntity<ApiResponse<Void>> handleOptimisticLockConflict(OptimisticLockConflictException e) {
        return respond(HttpStatus.CONFLICT, "OPTIMISTIC_LOCK_CONFLICT", e);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException e) {
        return respond(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", e);
    }

    /** 예상하지 못한 오류. SQL 같은 내부 정보는 숨기고, traceId로 로그를 찾을 수 있게 한다. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e) {
        ApiResponse<Void> body = ApiResponse.error("INTERNAL_ERROR", "일시적인 오류가 발생했습니다.");
        log.error("처리하지 못한 예외 traceId={}", body.getTraceId(), e);
        return ResponseEntity.internalServerError().body(body);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationFailed(e.getBindingResult().getFieldErrors());
    }

    /** 헤더나 쿼리 파라미터에 제약이 있는 메서드는 본문 검증 오류도 이 예외로 들어온다. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationFailed(e.getAllErrors());
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        HttpStatus httpStatus = HttpStatus.valueOf(status.value());
        ApiResponse<Void> response = ApiResponse.error(httpStatus.name(), "요청을 처리할 수 없습니다.");
        if (status.is5xxServerError()) {
            log.error("처리하지 못한 예외 traceId={}", response.getTraceId(), e);
        }
        return new ResponseEntity<>(response, headers, status);
    }

    private static ResponseEntity<Object> validationFailed(List<? extends MessageSourceResolvable> errors) {
        String message = errors.stream()
                .findFirst()
                .map(error -> error instanceof FieldError fe
                        ? fe.getField() + ": " + fe.getDefaultMessage()
                        : error.getDefaultMessage())
                .orElse(DEFAULT_VALIDATION_MESSAGE);
        return ResponseEntity.badRequest().body(ApiResponse.error("VALIDATION_FAILED", message));
    }

    private static ResponseEntity<ApiResponse<Void>> respond(HttpStatus status, String code, Exception e) {
        return ResponseEntity.status(status).body(ApiResponse.error(code, e.getMessage()));
    }
}
