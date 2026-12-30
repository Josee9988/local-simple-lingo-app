package com.simplelingo.web;

import com.simplelingo.profile.ProfileService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The Web App Manifest that makes SimpleLingo installable. It is served by the application, not as a static file,
 * so the installed app's description, language and shortcuts come in the learner's own language like the rest of
 * the interface.
 */
@RestController
class ManifestController {

    static final String MEDIA_TYPE = "application/manifest+json";

    private final MessageSource messages;
    private final ProfileService profile;

    ManifestController(MessageSource messages, ProfileService profile) {
        this.messages = messages;
        this.profile = profile;
    }

    @GetMapping(value = "/manifest.webmanifest", produces = MEDIA_TYPE)
    ResponseEntity<Map<String, Object>> manifest() {
        String language = profile.view().uiLanguage();
        Locale locale = Locale.forLanguageTag(language);
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("id", "/");
        manifest.put("name", text("app.name", locale));
        manifest.put("short_name", text("app.name", locale));
        manifest.put("description", text("pwa.description", locale));
        manifest.put("lang", language);
        manifest.put("start_url", "/session?source=pwa");
        manifest.put("scope", "/");
        manifest.put("display", "standalone");
        manifest.put("display_override", List.of("standalone", "minimal-ui"));
        manifest.put("orientation", "any");
        manifest.put("background_color", "#1c2452"); // the splash screen is the icon's navy, never white
        manifest.put("theme_color", "#2a78d6");
        manifest.put("categories", List.of("education", "productivity"));
        manifest.put("icons", List.of(
                icon("/icons/icon-192.png", "192x192", "image/png", "any"),
                icon("/icons/icon-512.png", "512x512", "image/png", "any"),
                icon("/icons/icon-maskable-192.png", "192x192", "image/png", "maskable"),
                icon("/icons/icon-maskable-512.png", "512x512", "image/png", "maskable"),
                icon("/icons/icon.svg", "any", "image/svg+xml", "any")));
        manifest.put("screenshots", List.of(
                screenshot("/screenshots/wide-home.jpg", "1180x880", "wide", text("pwa.screenshot.home", locale)),
                screenshot("/screenshots/wide-entries.jpg", "1180x880", "wide", text("pwa.screenshot.entries", locale)),
                screenshot("/screenshots/narrow-session.jpg", "780x1688", "narrow", text("pwa.screenshot.session", locale))));
        manifest.put("shortcuts", List.of(
                shortcut(text("pwa.shortcut.review", locale), "/session?source=shortcut", "/icons/icon-192.png"),
                shortcut(text("pwa.shortcut.failed", locale), "/session?mode=failed&source=shortcut", "/icons/icon-192.png"),
                shortcut(text("pwa.shortcut.add", locale), "/entries?source=shortcut", "/icons/icon-192.png")));
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(manifest);
    }

    private String text(String key, Locale locale) {
        return messages.getMessage(key, null, locale);
    }

    private static Map<String, Object> icon(String src, String sizes, String type, String purpose) {
        return Map.of("src", src, "sizes", sizes, "type", type, "purpose", purpose);
    }

    private static Map<String, Object> screenshot(String src, String sizes, String formFactor, String label) {
        return Map.of("src", src, "sizes", sizes, "type", "image/jpeg", "form_factor", formFactor, "label", label);
    }

    private static Map<String, Object> shortcut(String name, String url, String icon) {
        return Map.of("name", name, "url", url, "icons", List.of(Map.of("src", icon, "sizes", "192x192", "type", "image/png")));
    }
}
