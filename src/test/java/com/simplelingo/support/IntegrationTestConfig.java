package com.simplelingo.support;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class IntegrationTestConfig {

    public static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    public static final Instant START = LocalDate.of(2026, 3, 10).atTime(9, 0).atZone(ZONE).toInstant();

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:16"));
    }

    @Bean
    @Primary
    MutableClock testClock() {
        return new MutableClock(START, ZONE);
    }
}
