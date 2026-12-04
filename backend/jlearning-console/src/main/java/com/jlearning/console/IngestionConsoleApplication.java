package com.jlearning.console;

import com.jlearning.infrastructure.ingestion.IngestionScheduler;
import com.jlearning.infrastructure.persistence.ContentItemSourceBackfill;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

import java.util.Arrays;

/**
 * The ingestion console (docs/ingestionConsoleApp.md): runs one ingestion pass and exits with a code
 * a scheduler can act on.
 * <p>
 * Loads only the infrastructure an ingestion run needs. It leaves out the JWT and password beans
 * (they need {@code JWT_SECRET}), the in-app daily scheduler and the web start-up backfill (§4.2).
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ComponentScan(
        basePackages = {"com.jlearning.console", "com.jlearning.infrastructure"},
        excludeFilters = {
                @ComponentScan.Filter(type = FilterType.REGEX, pattern = "com\\.jlearning\\.infrastructure\\.security\\..*"),
                @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                        classes = {IngestionScheduler.class, ContentItemSourceBackfill.class})
        })
@EnableMongoRepositories(basePackages = "com.jlearning.infrastructure.persistence")
@EntityScan("com.jlearning.infrastructure.persistence")
public class IngestionConsoleApplication {

    public static void main(String[] args) {
        // Help and usage errors need no database, so answer them before Spring starts.
        try {
            if (ConsoleArguments.parse(args).command() == ConsoleArguments.Command.HELP) {
                System.out.println(ConsoleArguments.USAGE);
                System.exit(ExitCodes.OK);
            }
        } catch (ConsoleArguments.UsageException e) {
            System.err.println(e.getMessage());
            System.err.println();
            System.err.println(ConsoleArguments.USAGE);
            System.exit(ExitCodes.USAGE);
        }
        if (Arrays.asList(args).contains("--verbose")) {
            // Echo framework logs to the terminal too; they normally go only to the log file.
            System.setProperty("logging.threshold.console", "INFO");
        }
        SpringApplication app = new SpringApplication(IngestionConsoleApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        // GracefulShutdown closes the context itself, after a cancelled run has saved and released its lock.
        app.setRegisterShutdownHook(false);

        int code;
        try {
            ConfigurableApplicationContext context = app.run(args);
            code = SpringApplication.exit(context);
        } catch (RuntimeException e) {
            // Start-up failed (bad configuration, MongoDB unreachable). Logs are off on the console, so say why.
            System.err.println("Ingestion console could not start: " + rootCause(e).getMessage());
            System.err.println("Details are in " + System.getProperty("logging.file.name",
                    envOr("INGEST_LOG_FILE", ConsoleConfiguration.DEFAULT_LOG_FILE)));
            code = ExitCodes.FAILED;
        }
        System.exit(code);
    }

    private static Throwable rootCause(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return t;
    }

    private static String envOr(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
