package com.jlearning.core.shared;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The outcome of every core use case: success with a value, or a typed failure with helpful
 * messages and field-level validation errors. Expected business failures are returned, not thrown.
 */
public final class Result<T> {

    private final boolean success;
    private final T value;
    private final ErrorType errorType;
    private final List<String> messages;
    private final List<ValidationError> validationErrors;

    private Result(boolean success, T value, ErrorType errorType,
                   List<String> messages, List<ValidationError> validationErrors) {
        this.success = success;
        this.value = value;
        this.errorType = errorType;
        this.messages = List.copyOf(messages);
        this.validationErrors = List.copyOf(validationErrors);
    }

    public static <T> Result<T> ok(T value) {
        return new Result<>(true, value, null, List.of(), List.of());
    }

    public static <T> Result<T> ok(T value, String message) {
        return new Result<>(true, value, null, List.of(message), List.of());
    }

    public static <T> Result<T> invalid(List<ValidationError> errors) {
        if (errors == null || errors.isEmpty()) {
            throw new IllegalArgumentException("At least one validation error is required");
        }
        return new Result<>(false, null, ErrorType.VALIDATION,
                List.of("One or more fields are invalid."), errors);
    }

    public static <T> Result<T> invalid(String field, String message) {
        return invalid(List.of(new ValidationError(field, message)));
    }

    public static <T> Result<T> failure(ErrorType type, String message) {
        Objects.requireNonNull(type, "type");
        return new Result<>(false, null, type, List.of(message), List.of());
    }

    public static <T> Result<T> notFound(String message) {
        return failure(ErrorType.NOT_FOUND, message);
    }

    public static <T> Result<T> unauthorized(String message) {
        return failure(ErrorType.UNAUTHORIZED, message);
    }

    /** Re-types a failed result so it can be returned from a use case with a different value type. */
    public <U> Result<U> castFailure() {
        if (success) {
            throw new IllegalStateException("Cannot cast a successful result");
        }
        return new Result<>(false, null, errorType, messages, validationErrors);
    }

    public boolean isSuccess() {
        return success;
    }

    public boolean isFailure() {
        return !success;
    }

    /** The value of a successful result. Throws if the result failed. */
    public T getValue() {
        if (!success) {
            throw new IllegalStateException("Result failed: " + messages);
        }
        return value;
    }

    public Optional<T> value() {
        return Optional.ofNullable(value);
    }

    public ErrorType getErrorType() {
        return errorType;
    }

    public List<String> getMessages() {
        return messages;
    }

    public List<ValidationError> getValidationErrors() {
        return validationErrors;
    }

    @Override
    public String toString() {
        return success
                ? "Result[ok, value=" + value + "]"
                : "Result[failed, " + errorType + ", " + messages + ", " + validationErrors + "]";
    }
}
