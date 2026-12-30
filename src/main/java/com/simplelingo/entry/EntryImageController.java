package com.simplelingo.entry;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/entries")
@Tag(name = "Images", description = "Photos of notes, studied like long phrases (understood / half / not understood)")
public class EntryImageController {

    private final EntryService service;

    public EntryImageController(EntryService service) {
        this.service = service;
    }

    @PostMapping(path = "/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload a photo as an entry",
            description = "The picture is shown when studying and graded as understood, half or not understood, "
                    + "which decides how often it comes back. The web UI downsizes pictures before uploading and "
                    + "sends a small thumbnail with them.")
    @ApiResponse(responseCode = "400", description = "Not a JPEG, PNG, GIF or WebP image, or too large")
    @ApiResponse(responseCode = "409", description = "That exact picture is already stored")
    public EntryView upload(
            @Schema(description = "The picture") @RequestParam("file") MultipartFile file,
            @Schema(description = "Optional small preview") @RequestParam(value = "thumbnail", required = false) MultipartFile thumbnail,
            @Schema(description = "ISO 639-1 code of the language the notes are in") @RequestParam(required = false) String language,
            @Schema(description = "Short caption", example = "Tuesday's class notes") @RequestParam(required = false) String title,
            @Schema(description = "What the picture says or means; shown when you reveal it") @RequestParam(required = false) String notes)
            throws IOException {
        EntryService.requireImageSize(file.getSize()); // before reading it: the general limit for uploads is far higher
        EntryService.requireImageSize(thumbnail == null ? 0 : thumbnail.getSize());
        return service.createImage(language, title, notes, new EntryService.ImageUpload(file.getBytes(), thumbnail == null ? null : thumbnail.getBytes()));
    }

    @GetMapping("/{id}/image")
    @Operation(summary = "The picture of an image entry", description = "Cached for a year: the address given with the entry (`imageUrl`) changes when the picture does.")
    @ApiResponse(responseCode = "404", description = "No such image")
    public ResponseEntity<byte[]> image(@PathVariable long id,
                                        @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        EntryImage image = service.image(id);
        return serve(image.getSha256(), image.getContentType(), image.getData(), ifNoneMatch);
    }

    @GetMapping("/{id}/thumbnail")
    @Operation(summary = "A small preview of the picture", description = "Falls back to the full picture when no thumbnail was stored.")
    @ApiResponse(responseCode = "404", description = "No such image")
    public ResponseEntity<byte[]> thumbnail(@PathVariable long id,
                                            @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return service.thumbnail(id)
                .map(small -> serve(small.sha256() + "-t", small.contentType(), small.data(), ifNoneMatch))
                .orElseGet(() -> image(id, ifNoneMatch));
    }

    private static ResponseEntity<byte[]> serve(String tag, String contentType, byte[] data, String ifNoneMatch) {
        String etag = "\"" + tag + "\"";
        CacheControl cache = CacheControl.maxAge(365, TimeUnit.DAYS).cachePrivate().immutable();
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(cache).build();
        }
        return ResponseEntity.ok().eTag(etag).cacheControl(cache).contentType(MediaType.parseMediaType(contentType)).body(data);
    }
}
