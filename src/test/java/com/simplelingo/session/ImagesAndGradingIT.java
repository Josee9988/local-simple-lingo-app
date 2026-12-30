package com.simplelingo.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simplelingo.support.IntegrationTest;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** Photos of notes, the three-level grading of notes and photos, and answers that can be retried safely. */
class ImagesAndGradingIT extends IntegrationTest {

    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGP4z8DwHwAFAAH/q842iQAAAABJRU5ErkJggg==");

    private static byte[] anotherPng() {
        byte[] other = PNG.clone();
        other[other.length - 20] ^= 0x55; // different bytes, still starts like a PNG
        return other;
    }

    private ResultActions upload(byte[] data, String title, String notes) throws Exception {
        var request = multipart("/api/entries/image").file(new MockMultipartFile("file", "foto.jpg", "image/jpeg", data));
        if (title != null) request.param("title", title);
        if (notes != null) request.param("notes", notes);
        return mvc.perform(request);
    }

    private long uploadImage(String title, String notes) throws Exception {
        String body = read(upload(anotherPngWithSuffix(title), title, notes).andExpect(status().isCreated()));
        return ((Number) path(body, "$.id")).longValue();
    }

    private int counter;

    private byte[] anotherPngWithSuffix(String seed) {
        byte[] data = java.util.Arrays.copyOf(PNG, PNG.length + 8);
        byte[] salt = (seed + (counter++)).getBytes();
        System.arraycopy(salt, 0, data, PNG.length, Math.min(8, salt.length));
        return data;
    }

    private String review(long id, String result) throws Exception {
        return read(postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"" + result + "\"}").andExpect(status().isOk()));
    }

    // --- uploading ------------------------------------------------------------------------------------

    @Test
    void aPhotoBecomesAnImageEntryWithItsPictureUrl() throws Exception {
        upload(PNG, "Apuntes del martes", "El pretérito perfecto se forma con avere o essere")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("IMAGE"))
                .andExpect(jsonPath("$.front").value("Apuntes del martes"))
                .andExpect(jsonPath("$.back").value("El pretérito perfecto se forma con avere o essere"))
                .andExpect(jsonPath("$.typeOverridden").value(true))
                .andExpect(jsonPath("$.state").value("NEW"))
                .andExpect(jsonPath("$.imageUrl").value(org.hamcrest.Matchers.matchesPattern("/api/entries/\\d+/image\\?v=[0-9a-f]{12}")))
                .andExpect(jsonPath("$.thumbnailUrl").exists());
    }

    @Test
    void titleAndNotesAreOptional() throws Exception {
        upload(PNG, null, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.front").value("Imagen"))
                .andExpect(jsonPath("$.back").value(""));
    }

    @Test
    void thePictureIsServedWithItsRealTypeAndCacheHeaders() throws Exception {
        long id = uploadImage("x", null);
        byte[] bytes = mvc.perform(get("/api/entries/" + id + "/image"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().exists("ETag"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(bytes).startsWith(PNG);
    }

    @Test
    void aMatchingEtagGetsA304() throws Exception {
        long id = uploadImage("x", null);
        String etag = mvc.perform(get("/api/entries/" + id + "/image")).andReturn().getResponse().getHeader("ETag");
        mvc.perform(get("/api/entries/" + id + "/image").header("If-None-Match", etag)).andExpect(status().isNotModified());
    }

    @Test
    void theThumbnailIsServedWhenGivenAndTheFullPictureOtherwise() throws Exception {
        long without = uploadImage("a", null);
        mvc.perform(get("/api/entries/" + without + "/thumbnail")).andExpect(status().isOk()).andExpect(content().contentType("image/png"));

        var request = multipart("/api/entries/image")
                .file(new MockMultipartFile("file", "f.png", "image/png", anotherPngWithSuffix("with-thumb")))
                .file(new MockMultipartFile("thumbnail", "t.png", "image/png", PNG));
        String body = read(mvc.perform(request).andExpect(status().isCreated()));
        long withThumb = ((Number) path(body, "$.id")).longValue();
        byte[] thumb = mvc.perform(get("/api/entries/" + withThumb + "/thumbnail")).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(thumb).isEqualTo(PNG);
    }

    @Test
    void theDeclaredTypeIsIgnoredAndTheBytesDecide() throws Exception {
        upload("esto no es una imagen, aunque se llame foto.jpg".getBytes(), "x", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("imagen")));
    }

    @Test
    void theSamePictureCannotBeStoredTwice() throws Exception {
        upload(PNG, "primera", null).andExpect(status().isCreated());
        upload(PNG, "otra vez", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Esa imagen ya está guardada"));
    }

    @Test
    void hugePicturesAreRejected() throws Exception {
        byte[] huge = new byte[9 * 1024 * 1024];
        System.arraycopy(PNG, 0, huge, 0, PNG.length);
        upload(huge, "x", null).andExpect(status().isBadRequest());
    }

    @Test
    void aBrokenThumbnailDoesNotFailTheUpload() throws Exception {
        var request = multipart("/api/entries/image")
                .file(new MockMultipartFile("file", "f.png", "image/png", PNG))
                .file(new MockMultipartFile("thumbnail", "t.png", "image/png", "garbage garbage garbage".getBytes()));
        mvc.perform(request).andExpect(status().isCreated());
    }

    @Test
    void missingPicturesAre404() throws Exception {
        mvc.perform(get("/api/entries/999999/image")).andExpect(status().isNotFound());
        long wordId = createEntry("ciao", "hola");
        mvc.perform(get("/api/entries/" + wordId + "/image")).andExpect(status().isNotFound());
    }

    // --- managing image entries -----------------------------------------------------------------------

    @Test
    void notesCanBeEditedAndClearedButTheTypeIsFixed() throws Exception {
        long id = uploadImage("pizarra", "texto");
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"back\":\"\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.back").value("")).andExpect(jsonPath("$.type").value("IMAGE"));
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"front\":\"\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.front").value("Imagen"));
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"CARD\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"AUTO\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anEntryCannotBeTurnedIntoAnImage() throws Exception {
        long id = createEntry("ciao", "hola");
        mvc.perform(patch("/api/entries/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"IMAGE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void imagesAreFilterableAndCounted() throws Exception {
        createEntry("ciao", "hola");
        createEntry("non vedo l'ora di vederti", "tengo ganas de verte");
        uploadImage("foto", null);
        assertThat(this.<List<String>>path(read(getJson("/api/entries?type=IMAGE")), "$[*].front")).containsExactly("foto");
        getJson("/api/entries/facets")
                .andExpect(jsonPath("$.all").value(3)).andExpect(jsonPath("$.cards").value(1))
                .andExpect(jsonPath("$.notes").value(1)).andExpect(jsonPath("$.images").value(1));
    }

    @Test
    void deletingAnImageEntryRemovesItsPicture() throws Exception {
        long id = uploadImage("foto", null);
        mvc.perform(delete("/api/entries/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/entries/" + id + "/image")).andExpect(status().isNotFound());
    }

    @Test
    void imagesDoNotAppearInTheCsvExportAsText() throws Exception {
        uploadImage("foto", "notas");
        createEntry("ciao", "hola");
        String csv = mvc.perform(get("/api/export.csv")).andReturn().getResponse().getContentAsString();
        assertThat(csv).contains("ciao").doesNotContain("foto");
    }

    // --- studying them -----------------------------------------------------------------------------------

    @Test
    void anImageCardCarriesItsPictureAndAnnouncesThreeOutcomes() throws Exception {
        long id = uploadImage("pizarra", "el pasado");
        String card = read(getJson("/api/session"));
        assertThat(this.<String>path(card, "$[0].type")).isEqualTo("IMAGE");
        assertThat(this.<String>path(card, "$[0].imageUrl")).startsWith("/api/entries/" + id + "/image?v=");
        assertThat(this.<String>path(card, "$[0].prompt")).isEqualTo("pizarra");
        assertThat(this.<String>path(card, "$[0].answer")).isEqualTo("el pasado");
        assertThat(this.<Integer>path(card, "$[0].intervals.hard.days")).isGreaterThanOrEqualTo(0);
    }

    @Test
    void halfUnderstoodNotesAndImagesComeBackBetweenYesAndNo() throws Exception {
        long a = uploadImage("a", null);
        long b = uploadImage("b", null);
        long c = uploadImage("c", null);
        review(a, "REMEMBERED");
        review(b, "HARD");
        review(c, "STRUGGLED");
        // "no" comes back in minutes, "half" in a day or so, "yes" in days
        getJson("/api/entries?sort=DUE");
        List<String> order = path(read(getJson("/api/entries?sort=DUE")), "$[*].front");
        assertThat(order).containsExactly("c", "b", "a");
    }

    @Test
    void halfUnderstoodOnANoteIsAccepted() throws Exception {
        long note = createEntry("non vedo l'ora di vederti", "tengo ganas de verte");
        String outcome = review(note, "HARD");
        assertThat(this.<String>path(outcome, "$.result")).isEqualTo("HARD");
        assertThat(this.<String>path(outcome, "$.state")).isEqualTo("REVIEW");
    }

    @Test
    void halfUnderstoodIsRefusedForWords() throws Exception {
        long word = createEntry("ciao", "hola");
        postJson("/api/reviews", "{\"entryId\":" + word + ",\"result\":\"HARD\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("notas e imágenes")));
    }

    @Test
    void aPictureIsAlwaysStudiedPictureFirst() throws Exception {
        long id = uploadImage("pizarra", "texto");
        for (int i = 0; i < 4; i++) {
            assertThat(this.<String>path(read(getJson("/api/session?mode=PRACTICE&size=1")), "$[0].direction")).isEqualTo("FORWARD");
            review(id, i % 2 == 0 ? "STRUGGLED" : "HARD");
            clock.advance(Duration.ofMinutes(11));
        }
    }

    // --- retrying safely ----------------------------------------------------------------------------------

    @Test
    void theSameClientRefCountsOnlyOnce() throws Exception {
        long id = createEntry("ciao", "hola");
        String ref = UUID.randomUUID().toString();
        String body = "{\"entryId\":" + id + ",\"result\":\"STRUGGLED\",\"clientRef\":\"" + ref + "\"}";
        String first = read(postJson("/api/reviews", body).andExpect(status().isOk()));
        String second = read(postJson("/api/reviews", body).andExpect(status().isOk()));

        assertThat(this.<String>path(second, "$.result")).isEqualTo(this.<String>path(first, "$.result"));
        getJson("/api/entries").andExpect(jsonPath("$[0].reviews").value(1)).andExpect(jsonPath("$[0].failures").value(1));
    }

    @Test
    void differentClientRefsAreDifferentAnswers() throws Exception {
        long id = createEntry("ciao", "hola");
        for (int i = 0; i < 2; i++) {
            postJson("/api/reviews", "{\"entryId\":" + id + ",\"result\":\"STRUGGLED\",\"clientRef\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isOk());
        }
        getJson("/api/entries").andExpect(jsonPath("$[0].reviews").value(2));
    }

    @Test
    void theReplyIncludesTheCardAsItWillComeBack() throws Exception {
        long id = createEntry("sbrigarsi", "darse prisa");
        String outcome = review(id, "STRUGGLED");
        assertThat(this.<Number>path(outcome, "$.nextCard.entryId").longValue()).isEqualTo(id);
        assertThat(this.<String>path(outcome, "$.nextCard.direction")).as("a failed card returns the other way round").isEqualTo("BACKWARD");
        assertThat(this.<String>path(outcome, "$.nextCard.prompt")).isEqualTo("darse prisa");
        assertThat(this.<Integer>path(outcome, "$.nextCard.failures")).isEqualTo(1);
    }

    // --- keep practising and the first batch inside the page ---------------------------------------------------

    @Test
    void practiceModeKeepsGoingAfterTheDailyQuizIsDone() throws Exception {
        for (int i = 0; i < 9; i++) {
            createEntry("parola" + i, "palabra" + i);
        }
        List<Number> quiz = path(read(getJson("/api/session")), "$[*].entryId");
        assertThat(quiz).hasSize(5);
        for (Number id : quiz) review(id.longValue(), "REMEMBERED");

        getJson("/api/session").andExpect(jsonPath("$.length()").value(0)); // the quiz has nothing left today
        List<Number> more = path(read(getJson("/api/session?mode=PRACTICE")), "$[*].entryId");
        assertThat(more.size()).as("extra new cards beyond the daily allowance, plus cards about to be due").isGreaterThanOrEqualTo(4);
    }

    @Test
    void excludedEntriesNeverComeBack() throws Exception {
        long a = createEntry("a", "1");
        long b = createEntry("b", "2");
        long c = createEntry("c", "3");
        List<Number> ids = path(read(getJson("/api/session?mode=PRACTICE&exclude=" + a + "&exclude=" + b)), "$[*].entryId");
        assertThat(ids).extracting(Number::longValue).containsExactly(c);
        List<Number> csv = path(read(getJson("/api/session?exclude=" + a + "," + c)), "$[*].entryId");
        assertThat(csv).extracting(Number::longValue).containsExactly(b);
    }

    @Test
    void theSessionPageCarriesItsFirstBatchSoNothingNeedsToLoad() throws Exception {
        createEntry("ciao", "hola");
        String html = mvc.perform(get("/session")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("id=\"initial-batch\"", "\"mode\":\"SMART\"", "\"prompt\":\"ciao\"", "\"answer\":\"hola\"");
    }

    @Test
    void theEmbeddedBatchCannotBreakOutOfItsScriptElement() throws Exception {
        createEntry("</script><script>alert(1)</script>", "x");
        String html = mvc.perform(get("/session")).andReturn().getResponse().getContentAsString();
        assertThat(html).doesNotContain("</script><script>alert(1)");
        assertThat(html).contains("\\u003c/script>");
    }

    @Test
    void theEmbeddedBatchFollowsTheRequestedMode() throws Exception {
        long id = createEntry("ciao", "hola");
        review(id, "STRUGGLED");
        String failed = mvc.perform(get("/session?mode=failed")).andReturn().getResponse().getContentAsString();
        assertThat(failed).contains("\"mode\":\"FAILED\"", "\"prompt\":\"hola\"");
    }
}
