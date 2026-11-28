package com.jlearning.web.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** NFR-07: the admin account created at deployment. Supply the password through the environment. */
@ConfigurationProperties(prefix = "jlearning.seed-admin")
public record SeedAdminProperties(String username, String email, String password) {
}
