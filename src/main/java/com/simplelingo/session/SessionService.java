package com.simplelingo.session;

import com.simplelingo.config.SimpleLingoProperties;
import com.simplelingo.review.ReviewLogRepository;
import com.simplelingo.review.ReviewState;
import com.simplelingo.review.ReviewStateRepository;
import com.simplelingo.review.StudyCard;
import com.simplelingo.common.text.TextNormalizer;
import com.simplelingo.entry.Entry;
import com.simplelingo.entry.EntryService;
import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.ReviewScheduler;
import com.simplelingo.session.domain.NewCardPicker;
import com.simplelingo.session.domain.NewCardPicker.Kind;
import com.simplelingo.session.domain.SessionPlanner;
import com.simplelingo.session.domain.SessionPlanner.Candidate;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds sessions. The daily quiz ({@link SessionMode#SMART}) and "keep practising"
 * ({@link SessionMode#PRACTICE}) are planned by {@link SessionPlanner}, which spends a time budget on the cards
 * with the most value per second; {@link SessionMode#FAILED} ranks the entries you fail most.
 * Paused entries never appear.
 */
@Service
public class SessionService {

    private static final int MAX_BATCH = 50;
    private static final int UPCOMING_POOL = 100;
    /** How many new cards are looked at when choosing which to introduce: enough to vary, small enough to be quick. */
    private static final int OWN_POOL = 100;
    private static final int STARTER_POOL = 1200;
    private static final int PICTURE_POOL = 150;
    /** How many recent answers say how the learner is doing. */
    private static final int RECENT_ANSWERS = 30;

    @Schema(description = "What is waiting to be studied")
    public record Summary(
            @Schema(description = "Cards whose review date has come") long due,
            @Schema(description = "New cards still allowed today") long newAvailable,
            @Schema(description = "due + newAvailable: what the daily notification counts") long pending,
            @Schema(description = "Entries that have been failed at least once (practice mode)") long failed,
            @Schema(description = "When the next scheduled card comes due, if none is due yet; null when nothing is scheduled",
                    nullable = true) Instant nextDueAt) {
    }

    private final ReviewStateRepository states;
    private final ReviewLogRepository logs;
    private final ReviewScheduler scheduler;
    private final SimpleLingoProperties properties;
    private final Clock clock;
    private final RandomGenerator random = RandomGenerator.getDefault();

    public SessionService(ReviewStateRepository states, ReviewLogRepository logs, ReviewScheduler scheduler,
                          SimpleLingoProperties properties, Clock clock) {
        this.states = states;
        this.logs = logs;
        this.scheduler = scheduler;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param requestedSize exact number of cards wanted; {@code null} lets the mode decide (time budget for the quiz)
     * @param exclude       entries the client already has queued, so a follow-up batch never repeats them
     */
    @Transactional(readOnly = true)
    public List<StudyCard> next(Integer requestedSize, SessionMode mode, Collection<Long> exclude, String language) {
        Integer size = requestedSize == null ? null : Math.min(Math.max(requestedSize, 1), MAX_BATCH);
        Set<Long> excluded = exclude == null ? Set.of() : exclude.stream().filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toUnmodifiableSet());

        Instant now = clock.instant();
        List<ReviewState> picked = switch (mode) {
            case FAILED -> failed(size == null ? properties.session().practiceSize() : size, now, excluded, language);
            case PRACTICE -> plan(now, excluded, true, size, language);
            case SMART -> plan(now, excluded, false, size, language);
        };
        return picked.stream().map(s -> StudyCard.of(s, scheduler, now, clock.getZone())).toList();
    }

    private List<ReviewState> plan(Instant now, Set<Long> excluded, boolean practice, Integer size, String language) {
        SimpleLingoProperties.Session config = properties.session();
        int newAllowed = practice ? MAX_BATCH : (int) newQuotaLeft();

        Map<Long, ReviewState> byId = new HashMap<>();
        List<Candidate> due = candidates(states.findDue(now, CardState.NEW, language), excluded, byId, now);
        int wanted = Math.min(newAllowed, size != null ? size : practice ? config.practiceSize() : config.maxCards());
        List<Candidate> fresh = wanted == 0 ? List.of() : candidates(chooseNew(wanted, excluded, language), excluded, byId, now);
        List<Candidate> weak = candidates(states.findWeak(now, startOfToday(), CardState.REVIEW, EntryService.HARD_DIFFICULTY, language), excluded, byId, now);
        List<Candidate> upcoming = practice
                ? candidates(states.findUpcoming(now, CardState.REVIEW, language, PageRequest.of(0, UPCOMING_POOL + excluded.size())), excluded, byId, now)
                : List.of();

        SessionPlanner.Settings settings;
        if (size != null) {
            settings = new SessionPlanner.Settings(Integer.MAX_VALUE, size, size, newAllowed, reservedNew(config, size), config.learningShare());
        } else if (practice) {
            settings = new SessionPlanner.Settings(Integer.MAX_VALUE, 1, config.practiceSize(), newAllowed, reservedNew(config, config.practiceSize()), config.learningShare());
        } else {
            settings = new SessionPlanner.Settings(config.budgetSeconds(), config.minCards(), config.maxCards(), newAllowed, reservedNew(config, config.maxCards()), config.learningShare());
        }
        List<Long> planned = SessionPlanner.plan(SessionPlanner.Pools.of(due, fresh, weak, upcoming), settings, random);
        planned = withAPicture(planned, byId, List.of(fresh, upcoming, weak), due, settings.maxCards(),
                () -> candidates(states.findNewStarterPictures(CardState.NEW, language, EntryType.IMAGE, PageRequest.of(0, 3 + excluded.size())), excluded, byId, now));
        // never the same kind of card many times in a row: words, phrases and pictures take turns
        return NewCardPicker.breakRuns(planned, id -> kindOf(byId.get(id).getEntry())).stream().map(byId::get).toList();
    }

    /** About a third of a quiz, at most the configured number, is kept for new cards however many are due. */
    private static int reservedNew(SimpleLingoProperties.Session config, int cards) {
        return Math.min(config.minNewCards(), (cards + 2) / 3);
    }

    /**
     * A quiz of two cards or more always includes a picture, if one is available: when the plan has none, a picture takes the
     * place of the last card that was not due (so what must be reviewed is never given up), or is added if there is room. If no
     * picture is waiting among the planned pools (for example because today's new cards are used up), one more comes from the pictures you
     * have not seen yet: showing a single extra new picture is harmless and keeps every review varied.
     */
    private static List<Long> withAPicture(List<Long> planned, Map<Long, ReviewState> byId, List<List<Candidate>> sources, List<Candidate> due, int maxCards,
                                           java.util.function.Supplier<List<Candidate>> spare) {
        if (planned.size() < 2 || planned.stream().anyMatch(id -> byId.get(id).getEntry().getType() == EntryType.IMAGE)) {
            return planned;
        }
        Candidate picture = sources.stream().flatMap(List::stream).filter(c -> c.type() == EntryType.IMAGE && !planned.contains(c.id())).findFirst().orElse(null);
        if (picture == null) {
            picture = due.stream().filter(c -> c.type() == EntryType.IMAGE && !planned.contains(c.id())).findFirst().orElse(null);
        }
        if (picture == null) { // nothing in the pools (e.g. today's new cards are used up): one more picture from the material you have not seen yet
            picture = spare.get().stream().filter(c -> !planned.contains(c.id())).findFirst().orElse(null);
        }
        if (picture == null) {
            return planned;
        }
        Set<Long> mustReview = new java.util.HashSet<>();
        due.forEach(c -> mustReview.add(c.id()));
        List<Long> result = new ArrayList<>(planned);
        for (int i = result.size() - 1; i >= 0; i--) {
            if (!mustReview.contains(result.get(i))) {
                result.set(i, picture.id());
                return result;
            }
        }
        if (result.size() < maxCards) {
            result.add(picture.id());
        }
        return result;
    }

    /**
     * The new cards to introduce: the learner's own first, then starter material drawn as a mix of words, phrases and
     * pictures near the difficulty the recent answers suggest (see {@link NewCardPicker}).
     */
    private List<ReviewState> chooseNew(int wanted, Set<Long> excluded, String language) {
        List<ReviewState> pool = new ArrayList<>(states.findNewOwn(CardState.NEW, language, PageRequest.of(0, OWN_POOL + excluded.size())));
        pool.addAll(states.findNewStarterText(CardState.NEW, language, EntryType.IMAGE, PageRequest.of(0, STARTER_POOL + excluded.size())));
        pool.addAll(states.findNewStarterPictures(CardState.NEW, language, EntryType.IMAGE, PageRequest.of(0, PICTURE_POOL + excluded.size())));
        pool.removeIf(s -> excluded.contains(s.getEntryId()));
        Map<Long, ReviewState> byEntry = new HashMap<>();
        List<NewCardPicker.Option> options = new ArrayList<>(pool.size());
        for (ReviewState state : pool) {
            byEntry.put(state.getEntryId(), state);
            options.add(option(state.getEntry()));
        }
        double skill = NewCardPicker.skill(logs.recentResults(language, PageRequest.of(0, RECENT_ANSWERS)));
        return NewCardPicker.pick(options, wanted, skill, NewCardPicker.Mix.STANDARD, random).stream().map(byEntry::get).toList();
    }

    private static NewCardPicker.Option option(Entry entry) {
        Kind kind = kindOf(entry);
        int words = TextNormalizer.wordCount(entry.getFront());
        return new NewCardPicker.Option(entry.getId(), kind, entry.getPackId() == null,
                NewCardPicker.difficulty(kind, levelIndex(entry.getPackId()), words, entry.getFront().length()));
    }

    private static Kind kindOf(Entry entry) {
        return NewCardPicker.kindOf(entry.getType(), TextNormalizer.wordCount(entry.getFront()));
    }

    /** Pack ids read {@code language-level-topic} (it-b1-lavoro): 0 for A1 up to 5 for C2; 0 when there is no pack. */
    static int levelIndex(String packId) {
        if (packId == null) {
            return 0;
        }
        String[] parts = packId.split("-");
        if (parts.length > 1) {
            for (int i = 0; i < com.simplelingo.profile.Level.values().length; i++) {
                if (com.simplelingo.profile.Level.values()[i].name().equalsIgnoreCase(parts[1])) {
                    return i;
                }
            }
        }
        return 0;
    }

    private List<Candidate> candidates(List<ReviewState> found, Set<Long> excluded, Map<Long, ReviewState> byId, Instant now) {
        List<Candidate> candidates = new ArrayList<>();
        for (ReviewState s : found) {
            if (excluded.contains(s.getEntryId()) || byId.containsKey(s.getEntryId())) {
                continue;
            }
            byId.put(s.getEntryId(), s);
            candidates.add(new Candidate(
                    s.getEntryId(), s.getState(), s.getEntry().getType(), s.getLevel(),
                    scheduler.retrievability(s.toSchedule(), now),
                    s.getDifficulty() == null ? 5 : s.getDifficulty(),
                    s.getReviews(), s.getFailures()));
        }
        return candidates;
    }

    private List<ReviewState> failed(int size, Instant now, Set<Long> excluded, String language) {
        List<ReviewState> failed = new ArrayList<>(states.findFailed(CardState.NEW, language));
        failed.removeIf(s -> excluded.contains(s.getEntryId()));
        failed.sort(Comparator
                .comparingDouble((ReviewState s) -> -failureRate(s))
                .thenComparing(Comparator.comparingInt(ReviewState::getFailures).reversed())
                .thenComparingDouble(s -> scheduler.retrievability(s.toSchedule(), now)));
        return failed.stream().limit(size).toList();
    }

    private static double failureRate(ReviewState s) {
        return s.getReviews() == 0 ? 0 : (double) s.getFailures() / s.getReviews();
    }

    /** Cheap count used by the home page and the desktop notification. */
    @Transactional(readOnly = true)
    public Summary summary(String language) {
        Instant now = clock.instant();
        long due = states.countDue(now, CardState.NEW, language);
        long newAvailable = Math.min(states.countNew(CardState.NEW, language), newQuotaLeft());
        return new Summary(due, newAvailable, due + newAvailable, states.countFailed(CardState.NEW, language),
                states.findNextDue(now, CardState.NEW, language));
    }

    private long newQuotaLeft() {
        long introduced = logs.countIntroducedSince(startOfToday(), CardState.NEW);
        return Math.max(0, properties.session().newCardsPerDay() - introduced);
    }

    private Instant startOfToday() {
        return clock.instant().atZone(clock.getZone()).toLocalDate().atStartOfDay(clock.getZone()).toInstant();
    }
}
