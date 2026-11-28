package com.jlearning.web.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** NFR-03: versioned API documented with OpenAPI. Swagger UI is at /swagger-ui.html. */
@Configuration
public class OpenApiConfiguration {

    @Bean
    OpenAPI jlearningOpenApi() {
        return new OpenAPI()
                .info(new Info().title("jLearning API").version("v1")
                        .description("CQRS-style API: every operation is a POST of a named command or query."))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }
}
