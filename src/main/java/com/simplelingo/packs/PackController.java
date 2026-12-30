package com.simplelingo.packs;

import com.simplelingo.entry.EntryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/packs")
@Tag(name = "Starter packs", description = "Optional ready-made entries for people starting a language. Your own notes are the main way to fill the app.")
public class PackController {

    private final PackService service;

    public PackController(PackService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Packs that suit you",
            description = "Only for languages you study, translated into your base language, at a level that is not far below yours.")
    public List<PackService.PackInfo> available() {
        return service.available();
    }

    public record Visibility(boolean visible) {
    }

    @PutMapping("/{id}/visibility")
    @Operation(summary = "Hide or show a pack",
            description = "Hiding pauses the pack's entries (nothing is deleted) and stops it being added again; showing resumes them. "
                    + "A pack you never installed can be hidden too, so it is never added.")
    @ApiResponse(responseCode = "404", description = "No such pack, or it does not suit your languages and level")
    public PackService.PackInfo visibility(@PathVariable String id, @RequestBody Visibility body) {
        return service.setVisible(id, body.visible());
    }

    @GetMapping("/other-levels")
    @Operation(summary = "Starter entries from other levels",
            description = "How many starter entries are in your list that do not belong to your current level: those you never studied "
                    + "(removable) and those you did (kept).")
    public PackService.OtherLevels otherLevels() {
        return service.otherLevels();
    }

    @DeleteMapping("/other-levels")
    @Operation(summary = "Remove starter entries from other levels",
            description = "Removes the starter entries of other levels that you have never studied. What you have reviewed and everything "
                    + "you wrote yourself stays.")
    public PackService.Cleanup removeOtherLevels() {
        return service.removeOtherLevels();
    }

    @PostMapping("/{id}/install")
    @Operation(summary = "Add a pack's entries", description = "Entries you already have are skipped.")
    @ApiResponse(responseCode = "404", description = "No such pack, or it does not suit your languages and level")
    public EntryService.BulkResult install(@PathVariable String id) {
        return service.install(id);
    }
}
