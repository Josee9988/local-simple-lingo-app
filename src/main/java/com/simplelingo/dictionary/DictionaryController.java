package com.simplelingo.dictionary;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dictionary")
@Tag(name = "Dictionary", description = "Word-for-word translation suggestions while you type")
class DictionaryController {

    private final DictionaryService service;

    DictionaryController(DictionaryService service) {
        this.service = service;
    }

    @GetMapping("/{from}/{to}")
    @Operation(summary = "A dictionary from one language to another",
            description = "A JSON object whose keys are words (lower case) and whose values are their main translation, built from the free "
                    + "FreeDict dictionaries (Wiktionary data, CC BY-SA). The browser keeps it in memory and looks words up as you type. "
                    + "The first request for a pair may take a few seconds while it is downloaded and built; after that it is a local file.")
    @ApiResponse(responseCode = "204", description = "There is no dictionary for this pair (or it could not be downloaded): nothing to suggest, and no error")
    ResponseEntity<Resource> dictionary(@Parameter(description = "Language the words are in (ISO 639-1)", example = "it") @PathVariable String from,
                                        @Parameter(description = "Language of the translations (ISO 639-1)", example = "es") @PathVariable String to) throws IOException {
        Path file = service.dictionary(from, to).orElse(null);
        if (file == null) {
            return ResponseEntity.noContent().build(); // not an error: the app just has nothing to suggest for this pair
        }
        String etag = "\"" + Files.getLastModifiedTime(file).toMillis() + "-" + Files.size(file) + "\"";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
                .eTag(etag)
                .body(new FileSystemResource(file));
    }
}
