package com.jlearning.web.api;

import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Maps a Core {@link Result} to an HTTP response. The only place error types become status codes. */
public final class ResultResponses {

    private ResultResponses() {
    }

    public static <T> ResponseEntity<ApiResult<T>> toResponse(Result<T> result) {
        HttpStatus status = result.isSuccess() ? HttpStatus.OK : statusFor(result.getErrorType());
        return ResponseEntity.status(status).body(ApiResult.from(result));
    }

    public static HttpStatus statusFor(ErrorType type) {
        if (type == null) {
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }
        return switch (type) {
            case VALIDATION -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case LOCKED -> HttpStatus.LOCKED;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case UNEXPECTED -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
