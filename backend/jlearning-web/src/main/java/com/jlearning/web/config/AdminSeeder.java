package com.jlearning.web.config;

import com.jlearning.core.identity.usecase.SeedAdminCommand;
import com.jlearning.core.identity.usecase.SeedAdminHandler;
import com.jlearning.core.identity.usecase.SeedAdminResult;
import com.jlearning.core.shared.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Runs {@link SeedAdminCommand} once at startup (NFR-07). Does nothing if an admin already exists. */
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final SeedAdminHandler handler;
    private final SeedAdminProperties properties;

    public AdminSeeder(SeedAdminHandler handler, SeedAdminProperties properties) {
        this.handler = handler;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        Result<SeedAdminResult> result = handler.handle(
                new SeedAdminCommand(properties.username(), properties.email(), properties.password()));
        if (result.isSuccess()) {
            if (result.getValue().created()) {
                log.info("Seeded admin account '{}'", result.getValue().admin().username());
            } else {
                log.debug("Admin account already exists; seeding skipped");
            }
        } else {
            log.warn("Admin account was not seeded: {} {}. Set SEED_ADMIN_USERNAME, SEED_ADMIN_EMAIL and SEED_ADMIN_PASSWORD.",
                    result.getMessages(), result.getValidationErrors());
        }
    }
}
