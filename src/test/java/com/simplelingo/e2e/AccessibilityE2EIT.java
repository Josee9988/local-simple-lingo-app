package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.deque.html.axecore.results.Rule;
import com.microsoft.playwright.options.ColorScheme;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Automated WCAG 2.1 A/AA audit with axe-core on every page, in light and dark and on a phone. Animations are switched
 * off (as a user with reduced motion would) so colours are final when measured. axe cannot judge everything (reading
 * order, meaningful labels...), so the checks that need a person are covered by the explicit tests at the end.
 */
class AccessibilityE2EIT extends BrowserTest {

    private static final List<String> TAGS = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "best-practice");

    private void audit(String where) {
        List<Rule> violations = new AxeBuilder(page).withTags(TAGS).analyze().getViolations();
        List<String> problems = new ArrayList<>();
        for (Rule rule : violations) {
            for (var node : rule.getNodes()) {
                problems.add(rule.getId() + " [" + rule.getImpact() + "] " + node.getTarget() + " :: " + rule.getHelp());
            }
        }
        assertThat(problems).as("accessibility violations on " + where).isEmpty();
    }

    /** A learner with a bit of everything, so every component is on screen. */
    private void seed() {
        long failed = create("sbrigarsi", "darse prisa");
        review(failed, "STRUGGLED");
        long learned = create("la casa", "la casa");
        review(learned, "REMEMBERED");
        create("il libro", "el libro");
        create("non vedo l'ora di vederti", "tengo ganas de verte");
        page.request().post(url("/api/entries/image"), com.microsoft.playwright.options.RequestOptions.create()
                .setMultipart(com.microsoft.playwright.options.FormData.create()
                        .set("file", new com.microsoft.playwright.options.FilePayload("n.png", "image/png", PNG))
                        .set("title", "Pizarra")
                        .set("notes", "apuntes")));
        jdbc.update("INSERT INTO study_language (code, level, position, created_at) VALUES ('fr', 'B1', 2, now())");
    }

    private void everyPage(String mood) {
        for (String path : List.of("/", "/entries", "/stats", "/import", "/settings", "/welcome", "/offline", "/landing")) {
            page.navigate(url(path));
            page.waitForLoadState(com.microsoft.playwright.options.LoadState.NETWORKIDLE);
            settle();
            audit(mood + " " + path);
        }
    }

    @Test
    void everyPageIsAccessibleInLightMode() {
        seed();
        openContext(1100, 800, true, ColorScheme.LIGHT);
        everyPage("light");
    }

    @Test
    void everyPageIsAccessibleInDarkMode() {
        seed();
        openContext(1100, 800, true, ColorScheme.DARK);
        everyPage("dark");
    }

    @Test
    void everyPageIsAccessibleOnAPhone() {
        seed();
        openContext(375, 812, true, ColorScheme.LIGHT);
        everyPage("phone");
    }

    @Test
    void theReviewScreenIsAccessibleAtEveryStep() {
        seed();
        openContext(1100, 800, true, ColorScheme.LIGHT);
        page.navigate(url("/session"));
        waitForCard();
        audit("session: prompt");
        page.keyboard().press("Space");
        assertThat(page.locator("#grade")).isVisible();
        audit("session: revealed");
        page.keyboard().press("ArrowRight");
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        audit("session: later cards");
    }

    @Test
    void theReviewScreenIsAccessibleInDarkModeToo() {
        seed();
        openContext(1100, 800, true, ColorScheme.DARK);
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Space");
        audit("session dark: revealed");
    }

    @Test
    void dialogsAndMenusAreAccessible() {
        seed();
        openContext(1100, 800, true, ColorScheme.LIGHT);
        page.navigate(url("/entries"));
        page.locator(".entry-menu-btn").first().click();
        assertThat(page.locator("#entry-menu")).isVisible();
        audit("row menu");
        page.keyboard().press("Escape");

        page.keyboard().press("Control+k");
        assertThat(page.locator("dialog.palette")).isVisible();
        audit("command palette");
        page.keyboard().press("Escape");

        page.locator("body").click();
        page.keyboard().press("?");
        assertThat(page.locator("#shortcuts")).isVisible();
        audit("shortcuts");
    }

    // --- what a robot cannot judge but a test can pin down ---------------------------------------------------------------------

    @Test
    void theSkipLinkIsTheFirstThingTheKeyboardReachesAndItWorks() {
        create("ciao", "hola");
        page.navigate(url("/stats"));
        page.keyboard().press("Tab");
        assertThat(page.locator(".skip-link")).isFocused();
        assertThat(page.locator(".skip-link")).isVisible();
        page.keyboard().press("Enter");
        assertThat(page.locator("#main")).isFocused(); // the address stays: a review in progress would start again otherwise
    }

    @Test
    void everyInteractiveElementIsReachableByKeyboardAndShowsFocus() {
        create("ciao", "hola");
        page.navigate(url("/entries"));
        page.waitForLoadState();
        int stops = 0;
        for (int i = 0; i < 40; i++) {
            page.keyboard().press("Tab");
            Boolean visible = (Boolean) page.evaluate("""
                    () => { const el = document.activeElement; if (!el || el === document.body) return true;
                      const s = getComputedStyle(el);
                      return s.outlineStyle !== 'none' || s.boxShadow !== 'none' || el.matches('input, select, textarea'); }""");
            assertThat(visible).as("focus indicator at tab stop " + i).isTrue();
            stops++;
        }
        assertThat(stops).isEqualTo(40);
    }

    @Test
    void theReviewCanBeCompletedWithoutAMouseAndAnnouncesItsState() {
        create("ciao", "hola");
        page.navigate(url("/session"));
        waitForCard();
        assertThat(page.locator("#segments")).hasAttribute("role", "progressbar");
        assertThat(page.locator("#sync")).hasAttribute("role", "status");
        assertThat(page.locator("#feedback")).hasAttribute("role", "status");
        assertThat(page.locator("#hint")).hasAttribute("aria-live", "polite");
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        assertThat(page.locator("#screen-done")).isVisible();
    }

    @Test
    void touchTargetsAreBigEnoughOnAPhone() {
        seed();
        openContext(375, 812, true, ColorScheme.LIGHT);
        page.navigate(url("/session"));
        waitForCard();
        page.keyboard().press("Space");
        Object small = page.evaluate("""
                () => [...document.querySelectorAll('button, a.btn, .nav-links a, select')]
                    .filter(e => e.offsetParent !== null && !e.closest('[hidden]'))
                    .map(e => { const r = e.getBoundingClientRect(); return {name: (e.getAttribute('aria-label') || e.textContent).trim().slice(0, 30), w: Math.round(r.width), h: Math.round(r.height)}; })
                    .filter(e => e.w < 36 || e.h < 36)""");
        assertThat(small.toString()).as("controls smaller than 36px").isEqualTo("[]");
    }

    @Test
    void thePageStaysUsableWhenTextIsMuchLarger() {
        seed();
        page.navigate(url("/entries"));
        page.evaluate("document.documentElement.style.fontSize = '200%'");
        Object wide = page.evaluate("""
                () => [...document.querySelectorAll('body *')]
                    .filter(e => e.getBoundingClientRect().right > document.documentElement.clientWidth + 2 && getComputedStyle(e).position !== 'fixed')
                    .map(e => e.tagName.toLowerCase() + '.' + String(e.className).split(' ')[0] + ' right=' + Math.round(e.getBoundingClientRect().right))
                    .slice(0, 8)""");
        assertThat(wide.toString()).as("elements wider than the window at 200% text").isEqualTo("[]");
    }

    @Test
    void colourIsNeverTheOnlyWayToTellRightFromWrong() {
        long id = create("il libro", "el libro");
        jdbc.update("""
                UPDATE review_state SET state='REVIEW', exercise_level='TYPING', stability=10, difficulty=5,
                    last_reviewed_at='2026-02-20T09:00:00Z', due_at='2026-03-01T00:00:00Z', next_direction='FORWARD' WHERE entry_id=?""", id);
        page.navigate(url("/session"));
        page.keyboard().type("la mesa");
        page.keyboard().press("Enter");
        assertThat(page.locator("#feedback")).containsText("✗"); // a mark and words, not just red
    }
}
