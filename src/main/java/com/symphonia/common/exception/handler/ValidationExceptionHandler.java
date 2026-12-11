package com.symphonia.common.exception.handler;

import com.symphonia.common.exception.error.CommonErrorCode;
import com.symphonia.common.exception.error.ErrorCode;
import com.symphonia.common.exception.response.ErrorResponse;
import com.symphonia.common.exception.response.ValidationErrorResponse;
import com.symphonia.common.response.StandardResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ValidationExceptionHandler extends ResponseEntityExceptionHandler {
    // 전용 핸들러가 없는 ResponseEntityExceptionHandler의 나머지 예외 공통 처리. 응답 상태에 맞는 코드와 본문 status를 낸다.
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            Object body,
            @NonNull HttpHeaders headers,
            @NonNull HttpStatusCode statusCode,
            @NonNull WebRequest request) {
        logFallback(ex, statusCode);

        HttpStatus status = HttpStatus.valueOf(statusCode.value());
        return super.handleExceptionInternal(
                ex,
                StandardResponse.fail(status, ErrorResponse.of(toFallbackErrorCode(status))),
                headers,
                statusCode,
                request);
    }

    // 잘못된 URL 요청 시 발생 (404 Not Found)
    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex,
            @Nullable HttpHeaders headers,
            @Nullable HttpStatusCode status,
            @Nullable WebRequest request) {
        log.warn("[NoResourceFoundException] url={}", ex.getResourcePath());

        return buildErrorResponse(CommonErrorCode.NOT_FOUND);
    }

    // JSON 형식 오류 또는 필드 타입 불일치 시 발생
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            @Nullable HttpHeaders headers,
            @Nullable HttpStatusCode statusCode,
            @Nullable WebRequest request) {
        log.warn(
                "[HttpMessageNotReadableException] cause={}",
                ex.getMostSpecificCause().getClass().getSimpleName());

        return buildErrorResponse(CommonErrorCode.INVALID_JSON_FORMAT);
    }

    // 지원하지 않는 HTTP 메서드 요청 시 발생 (405 Method Not Allowed)
    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
            HttpRequestMethodNotSupportedException ex,
            @Nullable HttpHeaders headers,
            @Nullable HttpStatusCode statusCode,
            @Nullable WebRequest request) {
        log.warn("[HttpRequestMethodNotSupportedException] method={}", ex.getMethod());

        return buildErrorResponse(CommonErrorCode.METHOD_NOT_ALLOWED);
    }

    // 필수 RequestParam 누락 시 발생
    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException ex,
            @Nullable HttpHeaders headers,
            @Nullable HttpStatusCode status,
            @Nullable WebRequest request) {
        log.warn("[MissingServletRequestParameterException] paramName={}", ex.getParameterName());

        return buildErrorResponse(CommonErrorCode.MISSING_REQUEST_PARAMETER);
    }

    // @Valid, @Validated 바인딩 오류 시 발생 (주로 @RequestBody)
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            @Nullable HttpHeaders headers,
            @Nullable HttpStatusCode statusCode,
            @Nullable WebRequest request) {
        List<FieldError> fieldErrors = ex.getBindingResult().getFieldErrors();
        log.warn(
                "[MethodArgumentNotValidException] fields={}",
                fieldErrors.stream().map(FieldError::getField).toList());

        List<ValidationErrorResponse> violations =
                fieldErrors.stream().map(this::toValidationErrorResponse).toList();

        return buildValidationResponse(CommonErrorCode.METHOD_ARGUMENT_NOT_VALID, violations);
    }

    // PathVariable, RequestParam, RequestHeader에서 파라미터 타입 불일치 시 발생
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Object> handleMethodArgumentTypeMismatchException(
            MethodArgumentTypeMismatchException ex) {
        log.warn("[MethodArgumentTypeMismatchException] paramName={}", ex.getName());

        return buildErrorResponse(CommonErrorCode.METHOD_ARGUMENT_TYPE_MISMATCH);
    }

    // 필수 RequestHeader 누락 시 발생. 헤더 값은 토큰일 수 있으므로 이름만 남긴다.
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Object> handleMissingRequestHeaderException(
            MissingRequestHeaderException ex) {
        log.warn("[MissingRequestHeaderException] headerName={}", ex.getHeaderName());

        return buildErrorResponse(CommonErrorCode.MISSING_REQUEST_HEADER);
    }

    // RequestParam, PathVariable 등 제약 조건 위반 시 발생
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> handleConstraintViolationException(
            ConstraintViolationException ex) {
        log.warn(
                "[ConstraintViolationException] paths={}",
                ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .toList());

        List<ValidationErrorResponse> violations =
                ex.getConstraintViolations().stream().map(this::toValidationErrorResponse).toList();

        return buildValidationResponse(CommonErrorCode.CONSTRAINT_VIOLATION, violations);
    }

    private void logFallback(Exception ex, HttpStatusCode statusCode) {
        if (statusCode.is5xxServerError()) {
            log.error("[ExceptionInternal] message={}", ex.getMessage(), ex);
            return;
        }

        log.warn(
                "[ExceptionInternal] type={}, status={}",
                ex.getClass().getSimpleName(),
                statusCode.value());
    }

    private ErrorCode toFallbackErrorCode(HttpStatus status) {
        return switch (status) {
            case NOT_ACCEPTABLE -> CommonErrorCode.NOT_ACCEPTABLE;
            case UNSUPPORTED_MEDIA_TYPE -> CommonErrorCode.UNSUPPORTED_MEDIA_TYPE;
            default ->
                    status.is4xxClientError()
                            ? CommonErrorCode.INVALID_REQUEST
                            : CommonErrorCode.INTERNAL_SERVER_ERROR;
        };
    }

    private ResponseEntity<Object> buildErrorResponse(ErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getStatus()).body(toStandardResponse(errorCode));
    }

    private ResponseEntity<Object> buildValidationResponse(
            ErrorCode errorCode, List<ValidationErrorResponse> violations) {
        return ResponseEntity.status(errorCode.getStatus())
                .body(toStandardResponse(errorCode, violations));
    }

    private StandardResponse<ErrorResponse> toStandardResponse(ErrorCode errorCode) {
        return StandardResponse.fail(errorCode.getStatus(), ErrorResponse.of(errorCode));
    }

    private StandardResponse<ErrorResponse> toStandardResponse(
            ErrorCode errorCode, List<ValidationErrorResponse> violations) {
        return StandardResponse.fail(
                errorCode.getStatus(), ErrorResponse.of(errorCode, violations));
    }

    private ValidationErrorResponse toValidationErrorResponse(FieldError fieldError) {
        return ValidationErrorResponse.of(fieldError.getField(), fieldError.getDefaultMessage());
    }

    private ValidationErrorResponse toValidationErrorResponse(ConstraintViolation<?> violation) {
        String path = violation.getPropertyPath().toString();
        String field = path.substring(path.lastIndexOf(".") + 1);
        return ValidationErrorResponse.of(field, violation.getMessage());
    }
}
