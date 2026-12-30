package com.simplelingo.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Installing the app, using it without a connection, and the small touches that tell you where you stand. */
class PwaE2EIT extends BrowserTest {

    private void waitForServiceWorker() {
        page.navigate(url("/"));
        page.waitForLoadState();
        page.evaluate("navigator.serviceWorker.ready.then(() => true)");
        // the page is controlled once the worker has claimed it
        waitUntil("navigator.serviceWorker.controller !== null");
    }

    @Test
    void theServiceWorkerCachesTheAppShellAndTheOfflinePage() {
        create("ciao", "hola");
        waitForServiceWorker();
        Object cached = page.evaluate("caches.keys().then(async (keys) => { const c = await caches.open(keys[0]); return (await c.keys()).map(r => new URL(r.url).pathname); })");
        assertThat(((List<?>) cached).stream().map(Object::toString).toList()).contains("/offline", "/app/app.css", "/app/app.js");
    }

    @Test
    void withoutAConnectionYouGetAFriendlyPageInsteadOfTheBrowsersError() {
        create("ciao", "hola");
        waitForServiceWorker();
        context.setOffline(true);
        page.navigate(url("/entries"));
        assertThat(page.locator("h1")).hasText("Sin conexión");
        assertThat(page.locator("main a.btn")).hasAttribute("href", "/session");
        context.setOffline(false);
        page.locator("main a.btn").click();
        assertThat(page).hasURL(Pattern.compile(".*/session"));
    }

    @Test
    void theManifestIsLinkedAndValidForTheBrowser() {
        page.navigate(url("/"));
        assertThat(page.locator("link[rel=manifest]")).hasAttribute("href", "/manifest.webmanifest");
        Object manifest = page.evaluate("fetch('/manifest.webmanifest').then(r => r.json())");
        assertThat(manifest.toString()).contains("standalone", "maskable", "Repasar ahora");
    }

    @Test
    void theInstallButtonAppearsOnlyWhenTheBrowserOffersToInstall() {
        page.navigate(url("/settings"));
        page.waitForLoadState();
        assertThat(page.locator("[data-install]")).isHidden();
        assertThat(page.locator("[data-install-status]")).containsText("Chrome, Edge o Brave");

        // a browser that can install the app hands the page a prompt; stand in for it
        page.evaluate("""
                () => {
                    const event = new Event('beforeinstallprompt', {cancelable: true});
                    event.prompt = () => { window.promptShown = true; };
                    event.userChoice = Promise.resolve({outcome: 'accepted'});
                    window.dispatchEvent(event);
                }""");
        assertThat(page.locator("[data-install]")).isVisible();
        assertThat(page.locator("[data-install-status]")).containsText("instalarla ahora mismo");
        page.locator("[data-install]").click();
        waitUntil("window.promptShown === true");
        assertThat(page.locator("[data-install]")).isHidden();
    }

    @Test
    void theInstallCommandIsOnThePaletteOnlyWhenInstallingIsPossible() {
        page.navigate(url("/"));
        page.waitForLoadState();
        page.keyboard().press("Control+k");
        assertThat(page.locator("dialog[open]")).containsText("Estadísticas");
        assertThat(page.locator("dialog[open]")).not().containsText("Instalar la app");
        page.keyboard().press("Escape");

        page.evaluate("""
                () => {
                    const event = new Event('beforeinstallprompt', {cancelable: true});
                    event.prompt = () => {};
                    event.userChoice = Promise.resolve({outcome: 'dismissed'});
                    window.dispatchEvent(event);
                }""");
        page.keyboard().press("Control+k");
        assertThat(page.locator("dialog[open]")).containsText("Instalar la app");
    }

    // --- small touches in the flow -------------------------------------------------------------------------------------

    @Test
    void theWelcomeListOffersRealLanguageNamesWithTheCommonOnesFirst() {
        jdbc.update("UPDATE profile SET onboarded = FALSE");
        page.navigate(url("/welcome"));
        page.waitForSelector("#base option", new com.microsoft.playwright.Page.WaitForSelectorOptions().setState(com.microsoft.playwright.options.WaitForSelectorState.ATTACHED));
        Object names = page.evaluate("[...document.querySelectorAll('#base option')].map(o => o.textContent)");
        List<?> list = (List<?>) names;
        assertThat(list).hasSizeGreaterThan(30);
        assertThat(list.stream().map(Object::toString)).noneMatch(name -> name.matches("[a-z]{2,3}")); // no bare codes
        assertThat(list.stream().map(Object::toString).distinct().count()).isEqualTo(list.size());
        assertThat(page.locator("#base optgroup").first()).hasAttribute("label", "Más habituales");
        assertThat(page.locator("#base optgroup").first().locator("option").first()).hasText("Alemán");
    }

    @Test
    void whenNothingIsDueTheHomePageSaysWhenToComeBack() {
        review(create("ciao", "hola"), "STRUGGLED");
        page.navigate(url("/"));
        // (the test server runs on a frozen clock, so only the wording can be checked, not the interval)
        assertThat(page.locator("#next-due")).containsText("Próxima tarjeta: ");
    }

    @Test
    void theEndOfASessionSaysWhenTheNextCardComes() {
        create("ciao", "hola");
        page.navigate(url("/session"));
        page.keyboard().press("Space");
        page.keyboard().press("ArrowRight");
        assertThat(page.locator("#screen-done")).isVisible(); // the quiz is over; the next card is announced right there
        assertThat(page.locator("#done-next")).containsText("Próxima tarjeta: ");
    }
}
