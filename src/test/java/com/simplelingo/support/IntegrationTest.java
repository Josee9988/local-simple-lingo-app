package com.simplelingo.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Full application against a real PostgreSQL; every test is rolled back and starts at {@link IntegrationTestConfig#START}. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(IntegrationTestConfig.class)
@Transactional
public abstract class IntegrationTest {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Autowired
    private com.simplelingo.review.domain.ReviewScheduler scheduler;

    /** Every test starts as a learner who finished the welcome steps: Spanish speaker studying Italian (rolled back afterwards). */
    @BeforeEach
    void resetClockAndProfile() {
        clock.set(IntegrationTestConfig.START);
        scheduler.desiredRetention(0.90); // a test that changes the memory objective must not leak it into the next ones
        jdbc.update("UPDATE profile SET onboarded = TRUE, base_language = 'es'");
        jdbc.update("DELETE FROM study_language");
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('it', NULL, 1, now())");
    }

    protected ResultActions postJson(String url, String json) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    protected ResultActions getJson(String url) throws Exception {
        return mvc.perform(get(url));
    }

    protected long createEntry(String front, String back) throws Exception {
        String body = postJson("/api/entries", json("front", front, "back", back))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    protected String read(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    protected static <T> T path(String json, String expression) {
        return JsonPath.read(json, expression);
    }

    /** Builds a flat JSON object from alternating keys and string values. */
    protected static String json(String... keysAndValues) {
        StringBuilder out = new StringBuilder("{");
        for (int i = 0; i < keysAndValues.length; i += 2) {
            if (i > 0) {
                out.append(',');
            }
            out.append('"').append(keysAndValues[i]).append("\":");
            String value = keysAndValues[i + 1];
            out.append(value == null ? "null" : "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"");
        }
        return out.append('}').toString();
    }
}
