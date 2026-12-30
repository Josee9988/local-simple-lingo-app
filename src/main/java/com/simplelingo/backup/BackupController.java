package com.simplelingo.backup;

import com.simplelingo.backup.BackupService.Info;
import com.simplelingo.backup.BackupService.Restored;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/backups")
@Tag(name = "Backups", description = "A copy of everything you have, to keep or to bring back")
public class BackupController {

    private final BackupService service;

    public BackupController(BackupService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The copies kept on this computer", description = "Newest first. One is made on its own about once a day.")
    public List<Info> list() throws IOException {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Make a copy now")
    public Info create() throws IOException {
        return service.create();
    }

    @GetMapping("/live")
    @Operation(summary = "Download a copy of everything as it is now", description = "Nothing is stored: the file is made while it downloads.")
    public ResponseEntity<StreamingResponseBody> live() {
        StreamingResponseBody body = service::write;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("simplelingo-copy.json.gz").build().toString())
                .contentType(MediaType.parseMediaType("application/gzip")).body(body);
    }

    @GetMapping("/{name}")
    @Operation(summary = "Download a stored copy")
    public ResponseEntity<FileSystemResource> download(@PathVariable String name) throws IOException {
        var file = service.file(name);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .contentLength(Files.size(file)).contentType(MediaType.parseMediaType("application/gzip")).body(new FileSystemResource(file));
    }

    @DeleteMapping("/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a stored copy")
    public void delete(@PathVariable String name) throws IOException {
        service.delete(name);
    }

    @PostMapping("/{name}/restore")
    @Operation(summary = "Bring a stored copy back", description = "Replaces everything you have now with the contents of the copy, so it only works with `confirm=true`. What you had is saved as one more copy first.")
    public Restored restoreStored(@PathVariable String name, @RequestParam(defaultValue = "false") boolean confirm) throws IOException {
        requireConfirmation(confirm);
        var file = service.file(name);
        service.saveBeforeReplacing();
        try (var in = Files.newInputStream(file)) {
            return service.restore(in);
        }
    }

    @PostMapping(value = "/restore", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Bring back a copy from a file", description = "Replaces everything you have now, so it only works with `confirm=true`. What you had is saved as one more copy first.")
    public Restored restoreUpload(@RequestParam("file") MultipartFile file, @RequestParam(defaultValue = "false") boolean confirm) throws IOException {
        requireConfirmation(confirm);
        service.saveBeforeReplacing();
        try (var in = file.getInputStream()) {
            return service.restore(in);
        }
    }

    private static void requireConfirmation(boolean confirm) {
        if (!confirm) {
            throw new com.simplelingo.common.LocalizedException("error.confirmationRequired");
        }
    }
}
