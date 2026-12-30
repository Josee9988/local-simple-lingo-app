package com.simplelingo.web;

import com.simplelingo.entry.EntryService;
import com.simplelingo.profile.ProfileService;
import com.simplelingo.session.SessionService;
import com.simplelingo.stats.StatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What the home page shows, in a single cheap request. */
@RestController
@RequestMapping("/api")
@Tag(name = "Session")
class OverviewController {

    @Schema(description = "Today at a glance")
    record Overview(
            @Schema(description = "Cards waiting: due plus new ones still allowed today") long pending,
            long due, long newAvailable, long failed,
            @Schema(description = "Entries in total") long total,
            long newCards, long learning, long graduated,
            long reviewedToday, long rememberedToday,
            @Schema(description = "Consecutive days studied") int streak,
            @Schema(description = "When the next scheduled card comes due, if none is due now", nullable = true) Instant nextDueAt,
            @Schema(description = "Share of today's work already done, 0 to 1") double progress,
            @Schema(description = "Reviews a day you aim for") int goal,
            @Schema(description = "Streak freezes in hand: each one covers a day you miss") int streakFreezes,
            @Schema(description = "Seconds spent studying today") long secondsToday,
            @Schema(description = "Seconds a review takes you on average; null until some were timed", nullable = true) Double avgSeconds) {
    }

    private final SessionService sessions;
    private final StatsService stats;
    private final EntryService entries;
    private final ProfileService profile;

    OverviewController(SessionService sessions, StatsService stats, EntryService entries, ProfileService profile) {
        this.profile = profile;
        this.sessions = sessions;
        this.stats = stats;
        this.entries = entries;
    }

    @GetMapping("/overview")
    @Operation(summary = "Today at a glance", description = "Pending cards, entry counts, today's progress and the streak.")
    Overview overview(@Parameter(description = "Only this language (ISO 639-1)") @RequestParam(required = false) String language) {
        SessionService.Summary summary = sessions.summary(language);
        StatsService.Today today = stats.today(language);
        EntryService.Progress counts = entries.progress(language);
        long worked = today.reviewedInLanguage() + summary.pending(); // both of the same language, or the ring would mix them
        double progress = worked == 0 ? 0 : (double) today.reviewedInLanguage() / worked;
        return new Overview(summary.pending(), summary.due(), summary.newAvailable(), summary.failed(), counts.all(), counts.newEntries(),
                counts.learning(), counts.graduated(), today.reviewed(), today.remembered(), today.streakDays(), summary.nextDueAt(), progress,
                profile.dailyGoal(), today.streakFreezes(), today.seconds(), today.avgSeconds());
    }
}
