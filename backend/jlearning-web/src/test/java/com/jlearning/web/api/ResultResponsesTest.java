package com.jlearning.web.api;

import com.jlearning.core.shared.ErrorType;
import com.jlearning.core.shared.Result;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class ResultResponsesTest {

    @Test
    void successIs200WithData() {
        ResponseEntity<ApiResult<String>> response = ResultResponses.toResponse(Result.ok("x", "Done."));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().data()).isEqualTo("x");
        assertThat(response.getBody().messages()).containsExactly("Done.");
    }

    @Test
    void validationIs400WithFieldErrors() {
        ResponseEntity<ApiResult<String>> response = ResultResponses.toResponse(Result.invalid("email", "Bad."));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().validationErrors()).hasSize(1);
        assertThat(response.getBody().data()).isNull();
    }

    @Test
    void everyErrorTypeHasAStatus() {
        for (ErrorType type : ErrorType.values()) {
            assertThat(ResultResponses.statusFor(type).isError()).isTrue();
        }
        assertThat(ResultResponses.statusFor(ErrorType.LOCKED)).isEqualTo(HttpStatus.LOCKED);
        assertThat(ResultResponses.statusFor(ErrorType.UNAVAILABLE)).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
