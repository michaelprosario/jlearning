package com.jlearning.core.identity.usecase;

/** NFR-07: create the first admin at deployment. Does nothing if an admin already exists. */
public record SeedAdminCommand(String username, String email, String password) {

    @Override
    public String toString() {
        return "SeedAdminCommand[username=" + username + ", email=" + email + ", password=****]";
    }
}
