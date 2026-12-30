package com.simplelingo.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AboutIT extends IntegrationTest {

    @Test
    void saysWhatThisInstallationIsAndWhereItKeepsThings() throws Exception {
        String body = read(getJson("/api/about").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("SimpleLingo"))
                .andExpect(jsonPath("$.mode").value("server"))
                .andExpect(jsonPath("$.ownDatabase").value(false))
                .andExpect(jsonPath("$.dataDir").doesNotExist())
                .andExpect(jsonPath("$.languages").value(org.hamcrest.Matchers.greaterThanOrEqualTo(6))));
        assertThat(this.<String>path(body, "$.version")).isNotBlank();
        assertThat(this.<String>path(body, "$.database")).startsWith("PostgreSQL ");
        assertThat(this.<String>path(body, "$.java")).isNotBlank();
        assertThat(this.<String>path(body, "$.springBoot")).matches("\\d+\\.\\d+.*");
        assertThat(this.<String>path(body, "$.os")).isNotBlank();
        assertThat(this.<String>path(body, "$.backupDir")).contains("test-backups");
        assertThat(Instant.parse(path(body, "$.startedAt"))).isBefore(Instant.now());
        // the build information is written by the build itself
        assertThat(Instant.parse(path(body, "$.buildTime"))).isBetween(Instant.parse("2026-01-01T00:00:00Z"), Instant.now());
        assertThat(this.<String>path(body, "$.buildId")).hasSizeBetween(7, 8);
    }

    @Test
    void theBuildIdIsTheStartOfTheCommitWhenKnownAndAStableHashOtherwise() {
        Instant time = Instant.parse("2026-01-02T03:04:05Z");
        assertThat(AboutController.buildId("0123456789abcdef", "1.0.0", time)).isEqualTo("0123456");
        String hashed = AboutController.buildId("unknown", "1.0.0", time);
        assertThat(hashed).hasSize(8).matches("[0-9a-f]{8}");
        assertThat(AboutController.buildId("unknown", "1.0.0", time)).isEqualTo(hashed);
        assertThat(AboutController.buildId("unknown", "1.0.1", time)).isNotEqualTo(hashed);
        assertThat(AboutController.buildId(null, "1.0.0", null)).hasSize(8);
    }
}
