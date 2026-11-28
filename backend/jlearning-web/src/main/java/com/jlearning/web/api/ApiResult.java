package com.jlearning.web.api;

import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import com.jlearning.core.shared.ValidationError;

import java.util.List;

/** JSON envelope for every API response; mirrors the Core {@link Result}. */
public record ApiResult<T>(boolean success, T data, ErrorType errorType, List<String> messages,
                           List<ValidationError> validationErrors) {

    public static <T> ApiResult<T> from(Result<T> result) {
        return new ApiResult<>(result.isSuccess(), result.isSuccess() ? result.getValue() : null,
                result.getErrorType(), result.getMessages(), result.getValidationErrors());
    }

    public static ApiResult<Void> error(ErrorType type, String message) {
        return new ApiResult<>(false, null, type, List.of(message), List.of());
    }
}
