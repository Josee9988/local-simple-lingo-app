package com.simplelingo.session;

import com.simplelingo.entry.EntryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.simplelingo.review.StudyCard;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/session")
@Tag(name = "Session", description = "The short review session")
public class SessionController {

    private final SessionService service;
    private final EntryService entries;

    public SessionController(SessionService service, EntryService entries) {
        this.service = service;
        this.entries = entries;
    }

    @GetMapping
    @Operation(summary = "Next batch of cards",
            description = "SMART (default): the daily quiz, about 90 seconds of the cards worth most right now. "
                    + "PRACTICE: keep going: due cards, extra new ones, weak spots, cards about to be due. "
                    + "FAILED: the entries you fail most, due or not. Paused entries never appear. "
                    + "Each card carries the direction, exercise and picture the server chose.")
    public List<StudyCard> session(
            @Parameter(description = "Exact number of cards (1 to 50); omit to let the mode decide") @RequestParam(required = false) Integer size,
            @Parameter(description = "SMART (default), PRACTICE or FAILED") @RequestParam(required = false) SessionMode mode,
            @Parameter(description = "Entry ids the client already has queued, to avoid repeats") @RequestParam(required = false) List<Long> exclude,
            @Parameter(description = "Only this language (ISO 639-1); omit to mix every language you study") @RequestParam(required = false) String language,
            @Parameter(description = "Only entries with this label") @RequestParam(required = false) String tag) {
        List<Long> skip = exclude;
        if (tag != null && !tag.isBlank()) {
            // a session about one label: whatever does not have it is left out, as if the client already had it queued
            skip = new java.util.ArrayList<>(exclude == null ? List.of() : exclude);
            skip.addAll(entries.idsWithoutTag(tag));
        }
        return service.next(size, mode == null ? SessionMode.SMART : mode, skip, language);
    }

    @GetMapping("/summary")
    @Operation(summary = "What is waiting",
            description = "Cheap counts; the desktop notification uses `pending` to decide whether to bother you.")
    public SessionService.Summary summary(
            @Parameter(description = "Only this language (ISO 639-1)") @RequestParam(required = false) String language) {
        return service.summary(language);
    }
}
