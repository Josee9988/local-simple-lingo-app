package com.simplelingo.web;

import com.simplelingo.i18n.UiBundles;
import com.simplelingo.profile.FlagColors;
import com.simplelingo.profile.ProfileService;
import com.simplelingo.profile.ProfileService.LanguageView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What the single-page app needs to keep its look in step with the learner, without reloading. */
@RestController
@RequestMapping("/api/ui")
@Tag(name = "Interface", description = "Texts and colours of the interface")
class UiController {

    record Bundle(String locale, Map<String, String> messages) {
    }

    record Flag(String gradient) {
    }

    record LanguageFlag(String language, String gradient) {
    }

    private final UiBundles bundles;
    private final ProfileService profile;

    UiController(UiBundles bundles, ProfileService profile) {
        this.bundles = bundles;
        this.profile = profile;
    }

    @GetMapping("/bundle")
    @Operation(summary = "The interface texts in the learner's language",
            description = "Falls back to English for anything not translated yet.")
    Bundle bundle() {
        String locale = profile.view().uiLanguage();
        return new Bundle(locale, bundles.browser(locale));
    }

    @GetMapping("/flags")
    @Operation(summary = "The colours of every language that has them", description = "For the toy on the flag bar: click it to see another language's colours.")
    java.util.List<LanguageFlag> flags() {
        return FlagColors.all().stream().map(entry -> new LanguageFlag(entry.getKey(), entry.getValue())).toList();
    }

    @GetMapping("/flag")
    @Operation(summary = "The colours of the thin bar on top",
            description = "The flag of the language in focus; with none in focus, the only one studied, else the learner's own, else Spain.")
    Flag flag(@Parameter(description = "Language in focus (ISO 639-1)") @RequestParam(required = false) String scope) {
        var view = profile.view();
        String focus = scope != null && view.languages().stream().anyMatch(l -> l.code().equals(scope)) ? scope : null;
        return new Flag(FlagColors.gradient(FlagColors.languageFor(focus, view.languages().stream().map(LanguageView::code).toList(), view.baseLanguage())));
    }
}
