package com.simplelingo.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;

/** There is no login, so the owner's browser must not let other people's pages in. */
@TestPropertySource(properties = "simplelingo.allowed-hosts=study.example.org")
class LocalRequestsIT extends IntegrationTest {

    @Test
    void anotherSiteCannotChangeAnything() throws Exception {
        long id = createEntry("ciao", "hola");
        for (String site : new String[] {"cross-site", "same-site"}) {
            mvc.perform(post("/api/entries/" + id + "/reset").header("Sec-Fetch-Site", site)).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/entries/" + id + "/reset").header("Origin", "https://evil.example")).andExpect(status().isForbidden());
        mvc.perform(post("/api/entries/" + id + "/reset").header("Origin", "null")).andExpect(status().isForbidden());
        // the one that would have replaced the whole library, sent the way a form of another page would
        var file = new MockMultipartFile("file", "x.json", "application/json", "{}".getBytes());
        mvc.perform(multipart("/api/backups/restore").file(file).param("confirm", "true").header("Origin", "https://evil.example").header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden());
    }

    @Test
    void itsOwnPagesAndToolsThatAreNotBrowsersCan() throws Exception {
        long id = createEntry("ciao", "hola"); // no header at all, like curl
        mvc.perform(post("/api/entries/" + id + "/reset").header("Sec-Fetch-Site", "same-origin")).andExpect(status().isOk());
        mvc.perform(post("/api/entries/" + id + "/reset").header("Host", "localhost:65517").header("Origin", "http://localhost:65517")).andExpect(status().isOk());
        mvc.perform(post("/api/entries/" + id + "/reset").header("Host", "localhost:65517").header("Origin", "http://localhost:3000")).andExpect(status().isForbidden());
    }

    @Test
    void followingALinkFromAnotherPageStillWorks() throws Exception {
        mvc.perform(get("/stats").header("Sec-Fetch-Site", "cross-site")).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"evil.example", "127.0.0.1.evil.example", "localhost.evil.example"})
    void aNameSomebodyElseOwnsIsNotAnswered(String host) throws Exception {
        mvc.perform(get("/api/export.csv").with(request -> { request.setServerName(host); return request; })).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"localhost", "127.0.0.1", "[::1]", "192.168.1.20", "nas", "my-computer.local", "study.example.org"})
    void theOnesThatAreYoursAre(String host) throws Exception {
        mvc.perform(get("/api/entries").with(request -> { request.setServerName(host); return request; })).andExpect(status().isOk());
    }

    @Test
    void thePagesOnlyTalkToThisComputer() throws Exception {
        mvc.perform(get("/stats")).andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("connect-src 'self'")))
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void errorsSpringRaisesItselfReadAsSentences() throws Exception {
        getJson("/api/nothing-here").andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("problemDetail"))));
        mvc.perform(post("/api/entries").contentType("text/plain").content("x")).andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("problemDetail"))));
    }

    @Test
    void anAddressWrittenInAnotherWayIsTheSamePage() throws Exception {
        mvc.perform(get(java.net.URI.create("/%73tats"))).andExpect(status().isOk());
    }
}
