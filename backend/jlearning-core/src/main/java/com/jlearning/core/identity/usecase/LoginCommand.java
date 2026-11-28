package com.jlearning.core.identity.usecase;

/** LRN-02: sign in with username and password. */
public record LoginCommand(String username, String password) {

    @Override
    public String toString() {
        return "LoginCommand[username=" + username + ", password=****]";
    }
}
