package com.jlearning.web.api.learner;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/** The learner's user ID comes from the verified access token, never from the request body. */
final class SignedInLearner {

    private SignedInLearner() {
    }

    static UUID id(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            return null;
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
