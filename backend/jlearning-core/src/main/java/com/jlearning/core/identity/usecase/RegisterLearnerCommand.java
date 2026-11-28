package com.jlearning.core.identity.usecase;

/** LRN-01: create a learner account. */
public record RegisterLearnerCommand(String username, String email, String password) {

    @Override
    public String toString() {
        return "RegisterLearnerCommand[username=" + username + ", email=" + email + ", password=****]";
    }
}
