package com.simplelingo.entry;

import com.simplelingo.entry.domain.EntryType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/entries")
@Tag(name = "Entries", description = "The vocabulary list: search, edit, reorder, pause and reset")
public class EntryController {

    @Schema(description = "A new entry: Italian (or any text) on the front, its translation on the back")
    public record CreateRequest(
            @Schema(example = "sbrigarsi") @NotBlank String front,
            @Schema(example = "darse prisa") @NotBlank String back,
            @Schema(description = "ISO 639-1 code of the language this entry is in; defaults to the first language you study",
                    example = "it") String language) {
    }

    @Schema(description = "Partial update; every field is optional")
    public record PatchRequest(
            String front,
            String back,
            @Schema(description = "CARD or NOTE pins the type by hand; AUTO goes back to the length-based type",
                    example = "AUTO") String type,
            @Schema(description = "true pauses the entry (never offered in sessions), false resumes it") Boolean suspended,
            @Schema(description = "Move the entry to another language", example = "fr") String language,
            @Schema(description = "Your labels, separated by commas; an empty text removes them", example = "viaje, trabajo") String tags) {
    }

    @Schema(description = "Where to put an entry in the manual order")
    public record MoveRequest(
            @Schema(description = "Place it right before this entry; null sends it to the end of the list") Long beforeId) {
    }

    private final EntryService service;

    public EntryController(EntryService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List and search entries",
            description = "Text search ignores case and accents and looks at both sides. "
                    + "Without parameters it returns everything in manual order.")
    public List<EntryView> list(
            @Parameter(description = "Only this language (ISO 639-1); omit for all") @RequestParam(required = false) String language,
            @Parameter(description = "Words to find in either side") @RequestParam(required = false) String q,
            @Parameter(description = "Only cards or only notes") @RequestParam(required = false) EntryType type,
            @Parameter(description = "Quick view, e.g. FAILED or DUE") @RequestParam(required = false) EntryFilter filter,
            @Parameter(description = "Ordering; MANUAL is the order set by hand") @RequestParam(required = false) EntrySort sort,
            @Parameter(description = "Only entries with this label") @RequestParam(required = false) String tag) {
        return service.search(new EntryQuery(language, q, type, filter, sort, tag));
    }

    @GetMapping("/tags")
    @Operation(summary = "Your labels", description = "Every label in use and how many entries carry it, the most used first.")
    public List<EntryService.TagCount> tags(
            @Parameter(description = "Only this language (ISO 639-1); omit for all") @RequestParam(required = false) String language) {
        return service.tags(language);
    }

    @GetMapping("/facets")
    @Operation(summary = "Counts for each quick filter", description = "Lets a UI show how many entries each view would contain.")
    public EntryService.Facets facets(
            @Parameter(description = "Only this language (ISO 639-1); omit for all") @RequestParam(required = false) String language) {
        return service.facets(language);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an entry",
            description = "Fewer than 5 words on both sides makes a card, otherwise a note. New entries go to the top of the list.")
    @ApiResponse(responseCode = "409", description = "An equal entry already exists (ignoring case and accents)")
    public EntryView create(@Valid @RequestBody CreateRequest request) {
        return service.create(request.front(), request.back(), request.language());
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Edit an entry", description = "Change its text, pin its type, or pause/resume it.")
    @ApiResponse(responseCode = "404", description = "No such entry")
    @ApiResponse(responseCode = "409", description = "The edit would duplicate another entry")
    public EntryView update(@PathVariable long id, @RequestBody PatchRequest request) {
        return service.update(id, request.front(), request.back(), request.type(), request.suspended(), request.language(), request.tags());
    }

    @PostMapping("/{id}/move")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Reorder", description = "Moves the entry in the manual order of the list.")
    @ApiResponse(responseCode = "404", description = "No such entry")
    public void move(@PathVariable long id, @RequestBody MoveRequest request) {
        service.move(id, request.beforeId());
    }

    @PostMapping("/{id}/reset")
    @Operation(summary = "Reset progress", description = "The entry becomes new again; its review history stays in the log.")
    @ApiResponse(responseCode = "404", description = "No such entry")
    public EntryView reset(@PathVariable long id) {
        return service.reset(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an entry and all its history")
    @ApiResponse(responseCode = "404", description = "No such entry")
    public void delete(@PathVariable long id) {
        service.delete(id);
    }
}
