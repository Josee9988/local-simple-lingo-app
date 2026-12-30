package com.simplelingo.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {

    @Bean
    OpenAPI simpleLingoApi() {
        return new OpenAPI().info(new Info()
                .title("SimpleLingo API")
                .version("1.0")
                .description("""
                        Personal vocabulary trainer with FSRS spaced repetition.

                        Typical flow: `GET /api/session` returns the next cards; for each one `POST /api/reviews`
                        records how it went. Everything the web UI does goes through this API."""));
    }
}
