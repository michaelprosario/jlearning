package com.jlearning.core.shared;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResultTest {

    @Test
    void successCarriesTheValueAndMessage() {
        Result<String> result = Result.ok("value", "Done.");
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue()).isEqualTo("value");
        assertThat(result.getMessages()).containsExactly("Done.");
        assertThat(result.getErrorType()).isNull();
    }

    @Test
    void validationFailureCarriesFieldErrors() {
        Result<String> result = Result.invalid("email", "Email is required.");
        assertThat(result.isFailure()).isTrue();
        assertThat(result.getErrorType()).isEqualTo(ErrorType.VALIDATION);
        assertThat(result.getValidationErrors()).containsExactly(new ValidationError("email", "Email is required."));
        assertThatThrownBy(result::getValue).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void castFailureKeepsTheErrors() {
        Result<Integer> cast = Result.<String>notFound("Missing.").castFailure();
        assertThat(cast.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
        assertThat(cast.getMessages()).containsExactly("Missing.");
        assertThatThrownBy(() -> Result.ok("x").castFailure()).isInstanceOf(IllegalStateException.class);
    }
}
