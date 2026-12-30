package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.RequestOptions;
import com.simplelingo.support.IntegrationTestConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Shared setup for the browser tests: the real application, a real PostgreSQL and a real Chrome driven by Playwright.
 * It exercises what unit tests cannot: keyboard flows, gestures, layout, persistence in the browser.
 * Skipped automatically when Chrome is not installed; exclude with {@code -DexcludedGroups=e2e}.
 */
@Tag("e2e")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(IntegrationTestConfig.class)
public abstract class BrowserTest {

    protected static Playwright playwright;
    protected static Browser browser;

    @LocalServerPort
    protected int port;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    private com.simplelingo.review.domain.ReviewScheduler scheduler;

    /** Whether the guided tour counts as already seen (it would sit on top of the page under test). */
    protected boolean tourSeen = true;

    protected BrowserContext context;
    protected Page page;
    protected final List<String> consoleErrors = new ArrayList<>();

    @BeforeAll
    static void launchChrome() {
        try {
            playwright = Playwright.create(new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
            browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chrome").setHeadless(true));
        } catch (RuntimeException e) {
            if (System.getenv("CI") != null) {
                throw e; // where the tests decide whether something is published, "could not run" is not "passed"
            }
            browser = null;
        }
        assumeTrue(browser != null, "Google Chrome is not available: skipping browser tests");
    }

    @AfterAll
    static void closeChrome() {
        if (browser != null) browser.close();
        if (playwright != null) playwright.close();
    }

    /** Waits for something to be true in the page. (Playwright's own waitForFunction needs eval, which these pages do not allow.) */
    protected void waitUntil(String expression) {
        for (int i = 0; i < 200; i++) {
            if (Boolean.TRUE.equals(page.evaluate("() => Boolean(" + expression + ")"))) {
                return;
            }
            page.waitForTimeout(50);
        }
        throw new AssertionError("Never became true: " + expression);
    }

    @BeforeEach
    void freshDatabaseAndPage() {
        tourSeen = true;
        scheduler.desiredRetention(0.90);
        // The previous test's page may still have a request in flight: if the database reports a deadlock, try again
        for (int attempt = 1; ; attempt++) {
            try {
                jdbc.execute("TRUNCATE entry, review_state, review_log, installed_pack, earned_persona RESTART IDENTITY CASCADE");
                break;
            } catch (org.springframework.dao.PessimisticLockingFailureException deadlock) {
                if (attempt == 5) throw deadlock;
                try {
                    Thread.sleep(200L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw deadlock;
                }
            }
        }
        // A learner who finished the welcome steps: Spanish speaker studying Italian
        jdbc.update("UPDATE profile SET onboarded = TRUE, base_language = 'es', starter_material = TRUE, daily_goal = 10, desired_retention = 0.90");
        jdbc.update("DELETE FROM study_language");
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('it', NULL, 1, now())");
        openContext(1100, 800);
    }

    @AfterEach
    void closePage() {
        context.close();
    }

    protected void openContext(int width, int height) {
        openContext(width, height, false, com.microsoft.playwright.options.ColorScheme.LIGHT);
    }

    /** @param calm turns animations off (prefers-reduced-motion), so pixels and colours are final when measured */
    protected void openContext(int width, int height, boolean calm, com.microsoft.playwright.options.ColorScheme scheme) {
        if (context != null) context.close();
        context = browser.newContext(new Browser.NewContextOptions().setViewportSize(width, height).setLocale("es-ES")
                .setColorScheme(scheme)
                .setReducedMotion(calm ? com.microsoft.playwright.options.ReducedMotion.REDUCE : com.microsoft.playwright.options.ReducedMotion.NO_PREFERENCE));
        // the guided tour of the first visit would sit on top of the page under test: tests that look at it bring it back
        if (tourSeen) context.addInitScript("try { localStorage.setItem('simplelingo.tour', 'done'); } catch (e) {}");
        page = context.newPage();
        consoleErrors.clear();
        page.onConsoleMessage(message -> {
            if ("error".equals(message.type())) consoleErrors.add(message.text());
        });
        page.onPageError(consoleErrors::add);
    }

    protected String url(String path) {
        return "http://localhost:" + port + path;
    }

    protected long create(String front, String back) {
        String body = page.request().post(url("/api/entries"), RequestOptions.create()
                .setHeader("Content-Type", "application/json")
                .setData(Map.of("front", front, "back", back))).text();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    protected void review(long id, String result) {
        page.request().post(url("/api/reviews"), RequestOptions.create()
                .setHeader("Content-Type", "application/json")
                .setData(Map.of("entryId", id, "result", result)));
    }

    protected static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAQAAAADCAIAAAA7ljmRAAAAFElEQVR4nGOU64ligAEmBiSAwgEAJfQBCrnsP8kAAAAASUVORK5CYII=");

    protected int reviewsInDatabase() {
        return jdbc.queryForObject("SELECT count(*) FROM review_log", Integer.class);
    }

    /** Polls until the condition holds: the UI saves in the background, so the database catches up a moment later. */
    protected void eventually(java.util.function.BooleanSupplier condition, String description) throws InterruptedException {
        for (int i = 0; i < 60 && !condition.getAsBoolean(); i++) {
            Thread.sleep(100);
        }
        assertThat(condition.getAsBoolean()).as(description).isTrue();
    }

    /** Waits for entrance animations to finish: raw mouse input needs elements to stand still. */
    protected void settle() {
        // infinite decorative animations never finish, and scroll-driven ones only finish when scrolled: only wait for finite, time-based ones
        page.evaluate("Promise.all(document.getAnimations().filter(a => a.timeline === document.timeline && a.effect.getComputedTiming().iterations !== Infinity).map(a => a.finished.catch(() => null)))");
    }

    /** The card on screen is ready for input (not mid-transition, not waiting for the server). */
    protected void waitForCard() {
        assertThat(page.locator("#main")).hasAttribute("data-phase", Pattern.compile("prompt|typing|revealed"));
        assertThat(page.locator("#prompt")).not().isEmpty();
    }

    protected int stat(String field) {
        return JsonPath.read(page.request().get(url("/api/stats")).text(), "$." + field);
    }

    protected void waitForSavedReviews(int expected) throws InterruptedException {
        for (int i = 0; i < 40 && stat("reviewedToday") < expected; i++) {
            Thread.sleep(100); // the UI saves in the background: give it a moment
        }
        assertThat(stat("reviewedToday")).isEqualTo(expected);
    }
}
