package com.simplelingo.web;

import com.simplelingo.config.SimpleLingoProperties;
import com.simplelingo.i18n.UiBundles;
import com.simplelingo.profile.FlagColors;
import com.simplelingo.profile.ProfileService;
import com.simplelingo.profile.ProfileService.LanguageView;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ModelAttribute;
import tools.jackson.databind.json.JsonMapper;

/**
 * Data every page needs, rendered straight into the HTML so the browser never has to ask for it:
 * the interface language and its translations, who the learner is, and which language is in focus.
 */
@ControllerAdvice(assignableTypes = PageController.class)
class PageAdvice {

    /** Cookie holding the language in focus ("it", "fr"...); absent means "all of them". */
    static final String SCOPE_COOKIE = "sl_scope";

    private final ProfileService profile;
    private final UiBundles bundles;
    private final JsonMapper json;
    private final SimpleLingoProperties properties;

    PageAdvice(ProfileService profile, UiBundles bundles, JsonMapper json, SimpleLingoProperties properties) {
        this.profile = profile;
        this.bundles = bundles;
        this.json = json;
        this.properties = properties;
    }

    /** The language in focus, if the cookie names one the learner studies. */
    static String scope(String cookie, List<LanguageView> studied) {
        return cookie != null && studied.stream().anyMatch(l -> l.code().equals(cookie)) ? cookie : null;
    }

    @ModelAttribute
    void shared(@CookieValue(name = SCOPE_COOKIE, required = false) String scopeCookie, org.springframework.ui.Model model) {
        var view = profile.view();
        String scope = scope(scopeCookie, view.languages());
        Map<String, Object> context = new java.util.LinkedHashMap<>();
        context.put("locale", view.uiLanguage());
        context.put("base", view.baseLanguage());
        context.put("languages", view.languages());
        context.put("scope", scope);
        context.put("supported", view.supportedUi());
        context.put("onboarded", view.onboarded());
        // the thin bar on top wears the flag of what is being studied right now (see FlagColors for the fallbacks)
        context.put("flag", FlagColors.gradient(FlagColors.languageFor(scope,
                view.languages().stream().map(LanguageView::code).toList(), view.baseLanguage())));
        model.addAttribute("lang", view.uiLanguage());
        model.addAttribute("appContext", embed(context));
        model.addAttribute("i18nBundle", embed(bundles.browser(view.uiLanguage())));
        model.addAttribute("robots", properties.seo().index() ? "index,follow" : "noindex,nofollow");
    }

    /** JSON for a {@code <script type="application/json">}: "<" is escaped so it can never close the element. */
    private String embed(Object value) {
        return json.writeValueAsString(value).replace("<", "\\u003c");
    }
}
