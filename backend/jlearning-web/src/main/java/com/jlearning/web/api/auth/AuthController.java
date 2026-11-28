package com.jlearning.web.api.auth;

import com.jlearning.core.identity.usecase.LoginCommand;
import com.jlearning.core.identity.usecase.LoginHandler;
import com.jlearning.core.identity.usecase.LoginResult;
import com.jlearning.core.identity.usecase.LogoutCommand;
import com.jlearning.core.identity.usecase.LogoutHandler;
import com.jlearning.core.identity.usecase.RegisterLearnerCommand;
import com.jlearning.core.identity.usecase.RegisterLearnerHandler;
import com.jlearning.core.identity.usecase.UserSummary;
import com.jlearning.web.api.ApiResult;
import com.jlearning.web.api.ResultResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Account access", description = "LRN-01 registration, LRN-02 login and logout")
public class AuthController {

    private final RegisterLearnerHandler register;
    private final LoginHandler login;
    private final LogoutHandler logout;

    public AuthController(RegisterLearnerHandler register, LoginHandler login, LogoutHandler logout) {
        this.register = register;
        this.login = login;
        this.logout = logout;
    }

    @PostMapping("/register")
    @Operation(summary = "RegisterLearnerCommand", description = "Create a learner account.")
    public ResponseEntity<ApiResult<UserSummary>> register(@RequestBody RegisterLearnerCommand command) {
        return ResultResponses.toResponse(register.handle(command));
    }

    @PostMapping("/login")
    @Operation(summary = "LoginCommand", description = "Exchange a username and password for a JWT access token.")
    public ResponseEntity<ApiResult<LoginResult>> login(@RequestBody LoginCommand command) {
        return ResultResponses.toResponse(login.handle(command));
    }

    @PostMapping("/logout")
    @Operation(summary = "LogoutCommand", description = "End the session. The client discards its token.",
            security = @SecurityRequirement(name = "bearer"))
    public ResponseEntity<ApiResult<Void>> logout(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = jwt == null ? null : UUID.fromString(jwt.getSubject());
        return ResultResponses.toResponse(logout.handle(new LogoutCommand(userId)));
    }
}
