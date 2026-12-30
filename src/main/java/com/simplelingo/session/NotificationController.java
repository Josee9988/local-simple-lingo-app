package com.simplelingo.session;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The text of the daily desktop notification, already in the learner's language, so the script has nothing to translate. */
@RestController
@RequestMapping("/api/session")
@Tag(name = "Session")
public class NotificationController {

    public record Notification(long pending, String title, String body, String action) {
    }

    private final SessionService sessions;
    private final MessageSource messages;

    public NotificationController(SessionService sessions, MessageSource messages) {
        this.sessions = sessions;
        this.messages = messages;
    }

    @GetMapping("/notification")
    @Operation(summary = "Text of the daily notification",
            description = "`pending` is how many cards are waiting (0 means: do not notify); title, body and action are in the "
                    + "learner's language.")
    public Notification notification() {
        long pending = sessions.summary(null).pending();
        var locale = LocaleContextHolder.getLocale();
        String body = pending == 0 ? ""
                : messages.getMessage(pending == 1 ? "notification.body_one" : "notification.body_other", new Object[] {pending}, locale);
        return new Notification(pending, messages.getMessage("notification.title", null, locale), body,
                messages.getMessage("notification.action", null, locale));
    }
}
