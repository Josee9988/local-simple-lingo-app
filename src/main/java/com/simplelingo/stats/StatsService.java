package com.simplelingo.stats;

import com.simplelingo.config.SimpleLingoProperties;
import com.simplelingo.entry.EntryRepository;
import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.ReviewLogRepository;
import com.simplelingo.review.ReviewRow;
import com.simplelingo.review.ReviewState;
import com.simplelingo.review.ReviewStateRepository;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.Result;
import com.simplelingo.stats.domain.Streaks;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatsService {

    private static final int DAYS_BACK = 30;
    private static final int DAYS_AHEAD = 14;
    private static final int YEAR = 365;
    private static final int ACTIVITY_DAYS = 182;
    private static final int GROWTH_DAYS = 60;
    private static final int KIND_DAYS = 90;
    /** How many answers the average time is taken from. */
    private static final int TIMED_ANSWERS = 300;
    /** Upper limits, in days, of the memory-strength groups; anything longer falls in the last one. */
    private static final double[] MEMORY_LIMITS = {1, 3, 7, 14, 30, 90};

    @Schema(description = "Reviews on one day")
    public record Day(LocalDate date, int reviews, int remembered) {
    }

    @Schema(description = "Cards that will be due on one day (the first day also includes anything overdue)")
    public record Forecast(LocalDate date, int due) {
    }

    @Schema(description = "One of the entries you fail most")
    public record Hardest(long id, String front, String back, int failures, int reviews, String language,
                          @Schema(description = "Forgotten so often that it probably needs rewording") boolean leech) {
    }

    @Schema(description = "Reviews in one slot of the day or the week, and how many were remembered")
    public record Bucket(int reviews, int remembered) {
    }

    @Schema(description = "A running total on one day")
    public record Point(LocalDate date, long value) {
    }

    @Schema(description = "Reviews of one kind of entry in one language")
    public record Kind(EntryType type, String language, long reviews, long remembered) {
    }

    @Schema(description = "What a period added up to: used to compare it with the one before")
    public record Period(int reviews, int remembered, int activeDays, long seconds) {
    }

    @Schema(description = "Study statistics")
    public record Overview(
            @Schema(description = "Entries per scheduling state") Map<CardState, Long> byState,
            long entries,
            long cards,
            long notes,
            long images,
            long reviewedToday,
            long rememberedToday,
            @Schema(description = "Consecutive days with at least one review, counting today if you already studied") int streakDays,
            @Schema(description = "Share of graduated cards remembered over the period (30 days unless another range is asked for), 0 to 1; null without data")
            Double retention30,
            @Schema(description = "The days of the period, oldest first") List<Day> daily,
            @Schema(description = "Next 14 days, today first") List<Forecast> forecast,
            @Schema(description = "Up to 10 most failed entries") List<Hardest> hardest,
            @Schema(description = "Every review ever recorded") long totalReviews,
            @Schema(description = "Longest run of consecutive study days ever") int longestStreak,
            @Schema(description = "Most reviews done in a single day within the last year") int bestDay,
            @Schema(description = "Days with at least one review within the last year") int activeDays,
            @Schema(description = "Last 26 weeks, oldest first: the study calendar") List<Day> activity,
            @Schema(description = "Answers given in the period, by how they went") Map<Result, Integer> answers,
            @Schema(description = "Reviews by hour of the day (24 slots, from 00:00) over the last year") List<Bucket> byHour,
            @Schema(description = "Reviews by day of the week (7 slots, Monday first) over the last year") List<Bucket> byWeekday,
            @Schema(description = "Studied entries grouped by how long they should be remembered: <1, 1-3, 3-7, 7-14, 14-30, 30-90 and 90+ days")
            List<Integer> memory,
            @Schema(description = "Entries studied at least once, accumulated over the last 60 days") List<Point> growth,
            @Schema(description = "Reviews and remembered answers by kind of entry and language, last 90 days") List<Kind> byKind,
            @Schema(description = "Days the charts of the period cover: 30, 90 or 365") int range,
            @Schema(description = "The period (same length) just before this one") Period previous,
            @Schema(description = "This period") Period period,
            @Schema(description = "Seconds spent studying each day of the period (only reviews whose time was recorded)") List<Point> time,
            @Schema(description = "Seconds spent studying today") long secondsToday,
            @Schema(description = "How long a review takes on average, in seconds; null until some were timed") Double avgSeconds,
            @Schema(description = "Streak freezes in hand: each one covers a day you miss") int streakFreezes) {
    }

    private final ReviewStateRepository states;
    private final ReviewLogRepository logs;
    private final EntryRepository entries;
    private final Clock clock;
    private final SimpleLingoProperties properties;

    public StatsService(ReviewStateRepository states, ReviewLogRepository logs, EntryRepository entries, Clock clock, SimpleLingoProperties properties) {
        this.properties = properties;
        this.states = states;
        this.logs = logs;
        this.entries = entries;
        this.clock = clock;
    }

    /** What the home page needs of the history: a few small queries, however long it is. */
    public record Today(long reviewed, long remembered, long reviewedInLanguage, int streakDays, int streakFreezes, long seconds, Double avgSeconds) {
    }

    @Transactional(readOnly = true)
    public Today today(String language) {
        LocalDate today = LocalDate.now(clock);
        Instant start = today.atStartOfDay(clock.getZone()).toInstant();
        List<ReviewRow> reviews = logs.findSince(start, null);
        Streaks.Result streak = Streaks.compute(studyDays(), today);
        return new Today(reviews.size(), reviews.stream().filter(StatsService::remembered).count(), logs.countSince(start, language),
                streak.current(), streak.freezes(), reviews.stream().mapToLong(StatsService::millis).sum() / 1000, avgSeconds());
    }

    /** Every day with a review, ever. */
    private Set<LocalDate> studyDays() {
        ZoneId zone = clock.getZone();
        Set<LocalDate> days = new HashSet<>();
        for (long quarter : logs.studiedQuarters()) {
            days.add(Instant.ofEpochSecond(quarter * 900).atZone(zone).toLocalDate());
        }
        return days;
    }

    /** How long an answer takes lately, in seconds; null until some were timed. */
    private Double avgSeconds() {
        java.util.OptionalDouble average = logs.recentDurations(PageRequest.of(0, TIMED_ANSWERS)).stream().mapToInt(Integer::intValue).average();
        return average.isPresent() ? average.getAsDouble() / 1000 : null;
    }

    private static boolean remembered(ReviewRow review) {
        return review.result() != Result.STRUGGLED;
    }

    private static long millis(ReviewRow review) {
        return review.durationMs() == null ? 0 : review.durationMs();
    }

    /**
     * @param range    days the charts cover: 30, 90 or 365 (anything else means 30)
     * @param language only what was studied in it (all of them when null); the streak is about studying, whatever the language
     */
    @Transactional(readOnly = true)
    public Overview overview(int range, String language) {
        int days = range == 90 || range == 365 ? range : DAYS_BACK;
        ZoneId zone = clock.getZone();
        LocalDate today = LocalDate.now(clock);
        // the period asked for and the one before it, but never less than the last year (calendar and times of day)
        List<ReviewRow> all = logs.findSince(today.minusDays(Math.max(YEAR, 2L * days) - 1L).atStartOfDay(zone).toInstant(), language);
        Instant yearStart = today.minusDays(YEAR - 1L).atStartOfDay(zone).toInstant();
        List<ReviewRow> history = all.stream().filter(log -> !log.reviewedAt().isBefore(yearStart)).toList();
        Instant periodStart = today.minusDays(days - 1L).atStartOfDay(zone).toInstant();
        Instant previousStart = today.minusDays(2L * days - 1L).atStartOfDay(zone).toInstant();

        Map<LocalDate, int[]> perDay = new HashMap<>();
        for (ReviewRow log : history) {
            int[] counts = perDay.computeIfAbsent(log.reviewedAt().atZone(zone).toLocalDate(), d -> new int[2]);
            counts[0]++;
            if (remembered(log)) {
                counts[1]++;
            }
        }

        List<Day> daily = new ArrayList<>();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            int[] counts = perDay.getOrDefault(date, new int[2]);
            daily.add(new Day(date, counts[0], counts[1]));
        }
        int[] now = perDay.getOrDefault(today, new int[2]);
        Streaks.Result streak = Streaks.compute(studyDays(), today);
        Map<LocalDate, Long> millis = new HashMap<>();
        for (ReviewRow log : all) {
            millis.merge(log.reviewedAt().atZone(zone).toLocalDate(), millis(log), Long::sum);
        }
        List<Point> spent = new ArrayList<>();
        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            spent.add(new Point(date, millis.getOrDefault(date, 0L) / 1000));
        }

        List<Day> activity = new ArrayList<>();
        for (int i = ACTIVITY_DAYS - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            int[] counts = perDay.getOrDefault(date, new int[2]);
            activity.add(new Day(date, counts[0], counts[1]));
        }
        int bestDay = perDay.values().stream().mapToInt(counts -> counts[0]).max().orElse(0);

        return new Overview(
                byState(language),
                entries.countOf(null, language),
                entries.countOf(EntryType.CARD, language),
                entries.countOf(EntryType.NOTE, language),
                entries.countOf(EntryType.IMAGE, language),
                now[0],
                now[1],
                streak.current(),
                retention(history, periodStart),
                daily,
                forecast(today, zone, language),
                states.findMostFailed(language, PageRequest.of(0, 10)).stream()
                        .map(s -> new Hardest(s.getEntryId(), s.getEntry().getFront(), s.getEntry().getBack(),
                                s.getFailures(), s.getReviews(), s.getEntry().getLanguage(), s.getLapses() >= properties.scheduler().leechLapses()))
                        .toList(),
                logs.countSince(Instant.EPOCH, language),
                streak.longest(),
                bestDay,
                perDay.size(),
                activity,
                answers(history, periodStart),
                slots(history, zone, 24, time -> time.getHour()),
                slots(history, zone, 7, time -> time.getDayOfWeek().getValue() - 1),
                memory(language),
                growth(today, zone, language),
                byKind(today.minusDays(KIND_DAYS - 1L).atStartOfDay(zone).toInstant(), language),
                days,
                period(all, zone, previousStart, periodStart),
                period(all, zone, periodStart, null),
                spent,
                millis.getOrDefault(today, 0L) / 1000,
                avgSeconds(),
                streak.freezes());
    }

    /** What the reviews from {@code from} (included) until {@code until} (excluded, or now) add up to. */
    private static Period period(List<ReviewRow> all, ZoneId zone, Instant from, Instant until) {
        int reviews = 0;
        int remembered = 0;
        long millis = 0;
        Set<LocalDate> active = new HashSet<>();
        for (ReviewRow log : all) {
            Instant at = log.reviewedAt();
            if (at.isBefore(from) || (until != null && !at.isBefore(until))) {
                continue;
            }
            reviews++;
            if (remembered(log)) {
                remembered++;
            }
            millis += millis(log);
            active.add(at.atZone(zone).toLocalDate());
        }
        return new Period(reviews, remembered, active.size(), millis / 1000);
    }

    private static Map<Result, Integer> answers(List<ReviewRow> history, Instant since) {
        Map<Result, Integer> answers = new EnumMap<>(Result.class);
        for (Result result : Result.values()) {
            answers.put(result, 0);
        }
        for (ReviewRow log : history) {
            if (!log.reviewedAt().isBefore(since)) {
                answers.merge(log.result(), 1, Integer::sum);
            }
        }
        return answers;
    }

    private static List<Bucket> slots(List<ReviewRow> history, ZoneId zone, int count,
                                      java.util.function.ToIntFunction<java.time.ZonedDateTime> slot) {
        int[][] counts = new int[count][2];
        for (ReviewRow log : history) {
            int[] cell = counts[slot.applyAsInt(log.reviewedAt().atZone(zone))];
            cell[0]++;
            if (remembered(log)) {
                cell[1]++;
            }
        }
        List<Bucket> buckets = new ArrayList<>();
        for (int[] cell : counts) {
            buckets.add(new Bucket(cell[0], cell[1]));
        }
        return buckets;
    }

    private List<Integer> memory(String language) {
        int[] counts = new int[MEMORY_LIMITS.length + 1];
        for (double days : states.findStabilities(CardState.NEW, language)) {
            int group = 0;
            while (group < MEMORY_LIMITS.length && days >= MEMORY_LIMITS[group]) {
                group++;
            }
            counts[group]++;
        }
        return java.util.Arrays.stream(counts).boxed().toList();
    }

    /** Entries studied at least once, day by day: today's total minus whatever was first seen after each day. */
    private List<Point> growth(LocalDate today, ZoneId zone, String language) {
        Map<LocalDate, Integer> introduced = new HashMap<>();
        for (Instant first : logs.firstSeen(CardState.NEW, language)) {
            introduced.merge(first.atZone(zone).toLocalDate(), 1, Integer::sum);
        }
        long studied = byState(language).entrySet().stream()
                .filter(entry -> entry.getKey() != CardState.NEW).mapToLong(Map.Entry::getValue).sum();
        List<Point> growth = new ArrayList<>();
        long total = studied;
        for (int i = 0; i < GROWTH_DAYS; i++) {
            LocalDate date = today.minusDays(i);
            growth.add(new Point(date, Math.max(total, 0)));
            total -= introduced.getOrDefault(date, 0);
        }
        java.util.Collections.reverse(growth);
        return growth;
    }

    private List<Kind> byKind(Instant since, String language) {
        return logs.countByKindSince(since, Result.STRUGGLED, language).stream()
                .map(row -> new Kind((EntryType) row[0], (String) row[1], (Long) row[2], ((Number) row[3]).longValue()))
                .toList();
    }

    private Map<CardState, Long> byState(String language) {
        Map<CardState, Long> byState = new EnumMap<>(CardState.class);
        for (CardState state : CardState.values()) {
            byState.put(state, 0L);
        }
        for (Object[] row : states.countByState(language)) {
            byState.put((CardState) row[0], (Long) row[1]);
        }
        return byState;
    }

    /** Share of reviews of already-graduated cards that were remembered: the figure FSRS tries to keep near 90%. */
    private static Double retention(List<ReviewRow> history, Instant since) {
        int total = 0;
        int remembered = 0;
        for (ReviewRow log : history) {
            if (log.stateBefore() == CardState.REVIEW && !log.reviewedAt().isBefore(since)) {
                total++;
                if (remembered(log)) {
                    remembered++;
                }
            }
        }
        return total == 0 ? null : (double) remembered / total;
    }

    private List<Forecast> forecast(LocalDate today, ZoneId zone, String language) {
        int[] counts = new int[DAYS_AHEAD];
        for (Instant due : states.findDueDates(CardState.NEW, language)) {
            long offset = java.time.temporal.ChronoUnit.DAYS.between(today, due.atZone(zone).toLocalDate());
            if (offset < DAYS_AHEAD) {
                counts[(int) Math.max(offset, 0)]++;
            }
        }
        List<Forecast> forecast = new ArrayList<>();
        for (int i = 0; i < DAYS_AHEAD; i++) {
            forecast.add(new Forecast(today.plusDays(i), counts[i]));
        }
        return forecast;
    }
}
