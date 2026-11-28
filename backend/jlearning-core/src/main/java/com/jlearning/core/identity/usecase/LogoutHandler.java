package com.jlearning.core.identity.usecase;

import com.jlearning.core.shared.Result;

/**
 * LRN-02: logging out ends the session on the client, which discards its access token.
 * Access tokens are short-lived and stateless, so there is nothing to delete on the server yet.
 * Server-side revocation arrives with refresh tokens in LRN-13.
 */
public class LogoutHandler {

    public Result<Void> handle(LogoutCommand command) {
        if (command == null || command.userId() == null) {
            return Result.unauthorized("You are not signed in.");
        }
        return Result.ok(null, "Signed out.");
    }
}
