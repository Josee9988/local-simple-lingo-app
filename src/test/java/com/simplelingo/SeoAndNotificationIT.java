package com.simplelingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Search-engine metadata and the text of the desktop notification. */
class SeoAndNotificationIT extends IntegrationTest {

    private String page(String url) throws Exception {
        return mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    // --- SEO -----------------------------------------------------------------------------------------------

    @Test
    void everyPageHasATitleADescriptionACardAndTheRightLanguage() throws Exception {
        for (String url : List.of("/", "/session", "/entries", "/stats", "/import", "/settings", "/welcome", "/offline", "/landing")) {
            String html = page(url);
            assertThat(html).as(url).containsPattern("<title>[^<]+ · SimpleLingo</title>")
                    .containsPattern("<meta name=\"description\" content=\"[^\"]{30,}\"")
                    .contains("<html lang=\"es\"", "property=\"og:title\"", "property=\"og:description\"", "<link rel=\"manifest\"");
        }
    }

    @Test
    void theTitlesAreDistinctPerPage() throws Exception {
        List<String> titles = List.of("/entries", "/stats", "/import", "/settings").stream()
                .map(u -> { try { return page(u).replaceAll("(?s).*<title>([^<]+)</title>.*", "$1"); } catch (Exception e) { throw new IllegalStateException(e); } })
                .toList();
        assertThat(titles).doesNotHaveDuplicates();
    }

    @Test
    void aPrivateAppIsNotIndexedByDefault() throws Exception {
        assertThat(page("/entries")).contains("<meta name=\"robots\" content=\"noindex,nofollow\"");
        mvc.perform(get("/robots.txt")).andExpect(status().isOk()).andExpect(content().string("User-agent: *\nAllow: /landing$\nDisallow: /\n"));
    }

    @Test
    void onlyThePresentationPageMayBeFound() throws Exception {
        assertThat(page("/landing")).contains("<meta name=\"robots\" content=\"index,follow\"");
        for (String url : List.of("/session", "/settings", "/import", "/stats")) {
            assertThat(page(url)).as(url).contains("content=\"noindex,nofollow\"");
        }
    }

    @Test
    void theLanguageAttributeFollowsTheInterfaceLanguage() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"baseLanguage\":\"en\"}")).andExpect(status().isOk());
        assertThat(page("/stats")).contains("<html lang=\"en\"").containsPattern("<title>Stats · SimpleLingo</title>");
    }

    // --- the single-page shell ----------------------------------------------------------------------------------------

    @Test
    void everyAddressServesTheSamePageThatTheBrowserTurnsIntoTheApp() throws Exception {
        for (String url : List.of("/", "/session", "/entries", "/stats", "/import", "/settings", "/welcome", "/offline", "/landing")) {
            String html = page(url);
            assertThat(html).as(url).contains("<div id=\"root\">", "src=\"/app/app.js\"", "href=\"/app/app.css\"",
                    "id=\"app-context\"", "id=\"i18n-bundle\"", "id=\"initial-batch\"");
        }
    }

    // --- notification ---------------------------------------------------------------------------------------------------------

    @Test
    void theNotificationStaysSilentWhenNothingIsPending() throws Exception {
        getJson("/api/session/notification").andExpect(jsonPath("$.pending").value(0)).andExpect(jsonPath("$.body").value(""));
    }

    @Test
    void theNotificationIsWrittenInTheLearnersLanguageWithTheRightPlural() throws Exception {
        createEntry("ciao", "hola");
        getJson("/api/session/notification")
                .andExpect(jsonPath("$.pending").value(1))
                .andExpect(jsonPath("$.title").value("SimpleLingo"))
                .andExpect(jsonPath("$.body").value("Tienes 1 tarjeta. Unos minutos y listo."))
                .andExpect(jsonPath("$.action").value("Empezar"));
        createEntry("grazie", "gracias");
        getJson("/api/session/notification").andExpect(jsonPath("$.body").value("Tienes 2 tarjetas. Unos minutos y listo."));

        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"baseLanguage\":\"en\"}")).andExpect(status().isOk());
        getJson("/api/session/notification").andExpect(jsonPath("$.body").value("You have 2 cards. A few minutes and you're done."))
                .andExpect(jsonPath("$.action").value("Start"));
    }
}
