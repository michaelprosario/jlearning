package com.jlearning;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Composition root. Lives in the root package so component scanning and Spring Data repository
 * detection cover both the web and infrastructure modules. Core has no Spring annotations; its
 * use cases are wired in {@link com.jlearning.web.config.UseCaseConfiguration}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan("com.jlearning.web")
public class JLearningApplication {

    public static void main(String[] args) {
        SpringApplication.run(JLearningApplication.class, args);
    }
}
