package com.simplelingo.web;

import com.simplelingo.profile.ProfileService;
import com.simplelingo.review.StudyCard;
import com.simplelingo.session.SessionMode;
import com.simplelingo.session.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.HandlerMapping;
import tools.jackson.databind.json.JsonMapper;

/**
 * SimpleLingo is a single-page app: every address below serves the same document, with the learner's context and
 * translations embedded, and the browser draws the page from the JSON API. Serving each address (instead of only "/")
 * makes reloads, bookmarks and the notification link work, and gives each one its own title before any script runs.
 */
@Controller
class PageController {

    /** Address -> the name used for its title and description messages ({@code page.<name>.title}). */
    private static final Map<String, String> PAGES = Map.of(
            "/", "home", "/session", "session", "/entries", "entries", "/stats", "stats",
            "/import", "import", "/settings", "settings", "/welcome", "welcome", "/offline", "offline", "/landing", "landing");

    /** What the session page starts with; the browser checks that mode and size match the URL before using it. */
    record InitialBatch(SessionMode mode, Integer size, List<StudyCard> cards) {
    }

    private final SessionService sessions;
    private final ProfileService profile;
    private final JsonMapper json;

    PageController(SessionService sessions, ProfileService profile, JsonMapper json) {
        this.sessions = sessions;
        this.profile = profile;
        this.json = json;
    }

    @GetMapping({"/", "/session", "/entries", "/stats", "/import", "/settings", "/welcome", "/offline", "/landing"})
    String page(HttpServletRequest request, @CookieValue(name = PageAdvice.SCOPE_COOKIE, required = false) String scopeCookie,
                @RequestParam(required = false) SessionMode mode, @RequestParam(required = false) Integer size,
                @RequestParam(required = false) String tag, HttpServletResponse response, Model model) {
        // the page carries the cards to study now: going back to it must ask again, not show the ones already answered
        response.setHeader("Cache-Control", "no-store");
        // the pattern that matched, not the address as it was typed ("/%73ession", "/session;x=1")
        String page = PAGES.get(String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)));
        boolean onboarded = profile.view().onboarded();
        if (page.equals("home") && (!onboarded || profile.languageViews().isEmpty())) {
            page = "landing"; // nobody has done anything yet: "/" presents the app, and its button leads to the welcome steps
        }
        if (page.equals("session") && !onboarded) {
            return "redirect:/"; // first run: the landing explains the app and asks who you are and what you study
        }
        model.addAttribute("page", page);
        if (page.equals("landing")) {
            model.addAttribute("robots", "index,follow"); // the presentation page holds no personal data: it may be found
        }
        model.addAttribute("initialBatch", "null");
        if (page.equals("session") && tag == null) { // (practising one label is asked for by the page itself)
            // The first batch is rendered into the page, so the first card appears with the page itself:
            // no request, no spinner between tapping the notification and studying.
            String scope = PageAdvice.scope(scopeCookie, profile.languageViews());
            SessionMode effective = mode == null ? SessionMode.SMART : mode;
            String payload = json.writeValueAsString(new InitialBatch(effective, size, sessions.next(size, effective, List.of(), scope)));
            // "<" is escaped so the data can never close the script element it sits in
            model.addAttribute("initialBatch", payload.replace("<", "\\u003c"));
        }
        return "app";
    }
}
