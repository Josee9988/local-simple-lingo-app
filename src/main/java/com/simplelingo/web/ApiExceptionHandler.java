package com.simplelingo.web;

import com.simplelingo.common.LocalizedException;
import com.simplelingo.entry.DuplicateEntryException;
import com.simplelingo.entry.EntryNotFoundException;
import java.net.URI;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Maps errors to RFC 9457 problem details ({@code application/problem+json}). The {@code title} and {@code detail}
 * are written in the learner's language (see {@code static/i18n}); the {@code type} is a stable identifier.
 * Runs before Spring's own problem-detail handler so the project's problem types win.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
class ApiExceptionHandler {

    private static final String TYPE_BASE = "urn:simplelingo:problem:";

    private final MessageSource messages;

    ApiExceptionHandler(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler(DuplicateEntryException.class)
    ProblemDetail duplicate(DuplicateEntryException e) {
        return problem(HttpStatus.CONFLICT, "duplicate-entry", "problem.duplicate", e.key(), e.args());
    }

    @ExceptionHandler(EntryNotFoundException.class)
    ProblemDetail notFound(EntryNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "entry-not-found", "problem.notFound", "error.entryNotFound", e.id());
    }

    @ExceptionHandler(LocalizedException.class)
    ProblemDetail localized(LocalizedException e) {
        HttpStatus status = HttpStatus.valueOf(e.status());
        String type = e.key().substring(e.key().indexOf('.') + 1).replaceAll("([A-Z])", "-$1").toLowerCase();
        return problem(status, type, status == HttpStatus.CONFLICT ? "problem.conflict" : status == HttpStatus.NOT_FOUND ? "problem.notFound" : "problem.invalid",
                e.key(), e.args());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException e) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-request", "problem.invalid", "error.invalidRequest", e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid(MethodArgumentNotValidException e) {
        String fields = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField())
                .distinct()
                .reduce((a, b) -> a + ", " + b)
                .orElse("-");
        return problem(HttpStatus.BAD_REQUEST, "validation-failed", "problem.validation", "error.validation", fields);
    }

    /** Two requests did the same thing at the same time, and the database only let one of them. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail conflict(DataIntegrityViolationException e) {
        return problem(HttpStatus.CONFLICT, "conflict", "problem.conflict", "error.conflict");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail tooLarge(MaxUploadSizeExceededException e) {
        return problem(HttpStatus.CONTENT_TOO_LARGE, "file-too-large", "problem.invalid", "error.fileTooLarge");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadable(HttpMessageNotReadableException e) {
        return problem(HttpStatus.BAD_REQUEST, "malformed-body", "problem.malformed", "error.malformedBody");
    }

    private ProblemDetail problem(HttpStatus status, String type, String titleKey, String detailKey, Object... args) {
        var locale = LocaleContextHolder.getLocale();
        // Numbers go in as plain text: an id or a limit is not a quantity to be grouped ("2.000") by the locale
        Object[] plain = java.util.Arrays.stream(args).map(a -> a instanceof Number ? String.valueOf(a) : a).toArray();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, messages.getMessage(detailKey, plain, locale));
        problem.setTitle(messages.getMessage(titleKey, null, locale));
        problem.setType(URI.create(TYPE_BASE + type));
        return problem;
    }
}
