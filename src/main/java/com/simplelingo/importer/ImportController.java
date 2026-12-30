package com.simplelingo.importer;

import com.simplelingo.entry.EntryService;
import com.simplelingo.entry.TextPair;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/import")
@Tag(name = "Import / export")
public class ImportController {

    @Schema(description = "Text to parse; nothing is saved")
    public record PreviewRequest(
            @Schema(description = "Used to guess the format (.csv, .md)", example = "articulos.md") String filename,
            @NotNull String text,
            @Schema(description = "CSV, MARKDOWN or TEXT; detected when omitted") ImportFormat format,
            @Schema(description = "Language the entries are in; defaults to the first you study") String language) {
    }

    public record CommitRequest(@NotNull List<@NotNull TextPair> rows,
                                @Schema(description = "Language the entries are in") String language) {
    }

    private final ImportService service;

    public ImportController(ImportService service) {
        this.service = service;
    }

    @PostMapping("/preview")
    @Operation(summary = "Preview an import",
            description = "Parses CSV, Markdown tables or one-pair-per-line text and flags the rows that already exist.")
    public ImportService.Preview preview(@Valid @RequestBody PreviewRequest request) {
        return service.preview(request.filename(), request.text(), request.format(), request.language());
    }

    @PostMapping("/commit")
    @Operation(summary = "Import rows", description = "Creates the rows that do not exist yet, keeping their order, at the top of the list.")
    public EntryService.BulkResult commit(@Valid @RequestBody CommitRequest request) {
        return service.commit(request.rows(), request.language());
    }
}
