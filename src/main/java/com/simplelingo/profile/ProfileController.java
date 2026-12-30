package com.simplelingo.profile;

import com.simplelingo.common.LocalizedException;
import com.simplelingo.profile.ProfileService.LanguageView;
import com.simplelingo.profile.ProfileService.ProfileView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Profile", description = "Who is learning: the language they speak, the languages they study and their level in each")
public class ProfileController {

    @Schema(description = "Every field is optional")
    public record ProfileUpdate(
            @Schema(description = "ISO 639-1 code of the language you speak. The app speaks it (when translated) and "
                    + "translations go into it.", example = "es") String baseLanguage,
            @Schema(description = "true once the welcome steps are done") Boolean onboarded,
            @Schema(description = "false hides the starter material (it is paused, never deleted) and stops adding it; true brings it back") Boolean starterMaterial,
            @Schema(description = "Reviews a day you aim for, 1 to 500", example = "20") Integer dailyGoal,
            @Schema(description = "How likely you want to remember a card when it comes back, 0.70 to 0.97 (higher means more reviews)", example = "0.9") Double desiredRetention) {
    }

    public record LanguageRequest(
            @Schema(description = "ISO 639-1 code", example = "it") @NotBlank String code,
            @Schema(description = "CEFR level, or null when you would rather not say") Level level) {
    }

    public record LevelRequest(Level level) {
    }

    private final ProfileService service;
    private final ApplicationEventPublisher events;

    public ProfileController(ProfileService service, ApplicationEventPublisher events) {
        this.service = service;
        this.events = events;
    }

    @GetMapping("/profile")
    @Operation(summary = "The learner", description = "Base language, the interface language in use, the languages studied with their level "
            + "and how many entries each holds, and the interface languages available.")
    public ProfileView profile() {
        return service.view();
    }

    @PutMapping("/profile")
    @Operation(summary = "Change the base language or mark the welcome steps as done")
    @ApiResponse(responseCode = "400", description = "Not a known language code")
    public ProfileView update(@RequestBody ProfileUpdate update) {
        return service.update(update.baseLanguage(), update.onboarded(), update.starterMaterial(), update.dailyGoal(), update.desiredRetention());
    }

    @DeleteMapping("/data")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Erase everything and start again",
            description = "Permanently deletes all entries, pictures, schedules, review history and the languages you study, and "
                    + "restores the first-run state (the welcome steps come back). It only works with `confirm=true`. The backups stay, "
                    + "with one more made just before erasing: delete them too if you want nothing left.")
    @ApiResponse(responseCode = "400", description = "`confirm=true` is missing")
    public void erase(@Parameter(description = "Must be true: this deletes all your data for good") @RequestParam(defaultValue = "false") boolean confirm) {
        if (!confirm) {
            throw new LocalizedException("error.confirmationRequired");
        }
        events.publishEvent(new ProfileEvents.AboutToErase());
        service.eraseEverything();
    }

    @GetMapping("/languages")
    @Operation(summary = "Languages being studied")
    public List<LanguageView> languages() {
        return service.languageViews();
    }

    @GetMapping("/languages/catalog")
    @Operation(summary = "Every language that can be chosen", description = "ISO 639-1 codes; the browser names them in the interface language.")
    public List<String> catalog() {
        return LanguageCatalog.codes();
    }

    @PostMapping("/languages")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Study a language", description = "Adds it, or updates its level if it is already listed.")
    public LanguageView add(@Valid @RequestBody LanguageRequest request) {
        return service.add(request.code(), request.level());
    }

    @PatchMapping("/languages/{code}")
    @Operation(summary = "Change your level in a language")
    @ApiResponse(responseCode = "404", description = "That language is not in your list")
    public LanguageView level(@PathVariable String code, @RequestBody LevelRequest request) {
        return service.setLevel(code, request.level());
    }

    @DeleteMapping("/languages/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Stop listing a language")
    @ApiResponse(responseCode = "409", description = "It still has entries: those are never deleted as a side effect")
    public void remove(@PathVariable String code) {
        service.remove(code);
    }
}
