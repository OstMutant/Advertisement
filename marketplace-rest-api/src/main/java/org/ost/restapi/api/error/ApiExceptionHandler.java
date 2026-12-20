package org.ost.restapi.api.error;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.platform.apikey.model.ApiKeyAlreadyRevokedException;
import org.ost.platform.core.EditWindowClosedException;
import org.ost.platform.core.OptionalComponentUnavailableException;
import org.ost.platform.core.LastAdministratorException;
import org.ost.platform.core.SelfActionNotAllowedException;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.feedback.model.FeedbackHiddenException;
import org.ost.platform.feedback.model.FeedbackNotFlaggableException;
import org.ost.platform.feedback.model.FeedbackNotModeratableException;
import org.ost.platform.taxon.model.TaxonDeletedException;
import org.ost.platform.taxon.model.TaxonNotDeletedException;
import org.ost.restapi.api.patch.PatchValidationException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Maps the exceptions of the external REST API's controllers to HTTP statuses; scoped to {@code org.ost.restapi.api}, so Vaadin's own error handling is untouched. */
@RestControllerAdvice(basePackages = "org.ost.restapi.api")
public class ApiExceptionHandler {

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handleAccessDenied(AccessDeniedException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    // RFC 9110 §13.1.1: If-Match's precondition failed -- not a generic 409 Conflict.
    @ExceptionHandler(StaleWriteException.class)
    @ResponseStatus(HttpStatus.PRECONDITION_FAILED)
    public ErrorResponse handleStaleWrite(StaleWriteException ex) {
        return new ErrorResponse("The resource was modified by someone else — reload and retry.");
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleDuplicateKey(DuplicateKeyException ex) {
        return new ErrorResponse("A resource with this value already exists.");
    }

    @ExceptionHandler(LastAdministratorException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleLastAdministrator(LastAdministratorException ex) {
        return new ErrorResponse("The last active administrator cannot be removed or demoted.");
    }

    @ExceptionHandler(ApiKeyAlreadyRevokedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleApiKeyAlreadyRevoked(ApiKeyAlreadyRevokedException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    @ExceptionHandler(TaxonNotDeletedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleTaxonNotDeleted(TaxonNotDeletedException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    @ExceptionHandler(TaxonDeletedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleTaxonDeleted(TaxonDeletedException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    @ExceptionHandler(EditWindowClosedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleEditWindowClosed(EditWindowClosedException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    @ExceptionHandler(FeedbackNotFlaggableException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleFeedbackNotFlaggable(FeedbackNotFlaggableException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    @ExceptionHandler(FeedbackNotModeratableException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleFeedbackNotModeratable(FeedbackNotModeratableException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    @ExceptionHandler(FeedbackHiddenException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleFeedbackHidden(FeedbackHiddenException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    @ExceptionHandler(SelfActionNotAllowedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handleSelfAction(SelfActionNotAllowedException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    // The feature's starter is not installed in this application, so the request cannot be served here.
    @ExceptionHandler(OptionalComponentUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ErrorResponse handleOptionalComponentUnavailable(OptionalComponentUnavailableException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    @ExceptionHandler(TooManyAttemptsException.class)
    public ResponseEntity<ErrorResponse> handleTooManyAttempts(TooManyAttemptsException ex) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS);
        ex.retryAfter().ifPresent(wait -> response.header(HttpHeaders.RETRY_AFTER, String.valueOf(wait.toSeconds())));
        return response.body(new ErrorResponse(ex.getMessage()));
    }

    // An unexpected-state bug: answers 500 with the exception's message.
    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse handleIllegalState(IllegalStateException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ValidationErrorResponse handleValidation(MethodArgumentNotValidException ex) {
        return new ValidationErrorResponse(toFieldMessages(ex.getBindingResult().getFieldErrors().stream()));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ApiResponse(responseCode = "400", content = @Content(schema = @Schema(oneOf = {ValidationErrorResponse.class, ErrorResponse.class})))
    public Object handleMethodValidation(HandlerMethodValidationException ex) {
        List<ParameterValidationResult> results = ex.getParameterValidationResults();
        if (results.stream().noneMatch(ParameterErrors.class::isInstance)) {
            return new ErrorResponse(ex.getAllErrors().stream()
                    .map(MessageSourceResolvable::getDefaultMessage)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining("; ")));
        }
        return new ValidationErrorResponse(toFieldMessages(results.stream().flatMap(ApiExceptionHandler::toFieldErrors)));
    }

    @ExceptionHandler(PatchValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ValidationErrorResponse handlePatchValidation(PatchValidationException ex) {
        return new ValidationErrorResponse(ex.getFieldErrors());
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleNotFound(NoSuchElementException ex) {
        return new ErrorResponse("Resource not found.");
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleMissingHeader(MissingRequestHeaderException ex) {
        return new ErrorResponse("Required header " + ex.getHeaderName() + " is missing.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleIllegalArgument(IllegalArgumentException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    private static Stream<FieldError> toFieldErrors(ParameterValidationResult result) {
        if (result instanceof ParameterErrors errors) {
            return errors.getFieldErrors().stream();
        }
        String name = result.getMethodParameter().getParameterName();
        return result.getResolvableErrors().stream()
                .map(error -> new FieldError(name, name, Objects.requireNonNullElse(error.getDefaultMessage(), "invalid")));
    }

    private static Map<String, String> toFieldMessages(Stream<FieldError> errors) {
        return errors.collect(Collectors.toMap(FieldError::getField, fe -> fe.getDefaultMessage() != null ? fe.getDefaultMessage() : "invalid", (a, b) -> a));
    }
}
