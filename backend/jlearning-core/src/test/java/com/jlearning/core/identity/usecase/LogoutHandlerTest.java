package com.jlearning.core.identity.usecase;

import com.jlearning.core.shared.ErrorType;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class LogoutHandlerTest {

    private final LogoutHandler handler = new LogoutHandler();

    @Test
    void signedInUserCanLogOut() {
        assertThat(handler.handle(new LogoutCommand(UUID.randomUUID())).isSuccess()).isTrue();
    }

    @Test
    void anonymousLogoutIsUnauthorized() {
        assertThat(handler.handle(new LogoutCommand(null)).getErrorType()).isEqualTo(ErrorType.UNAUTHORIZED);
    }
}
