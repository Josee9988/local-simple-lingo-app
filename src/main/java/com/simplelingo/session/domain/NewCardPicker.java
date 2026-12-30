package com.simplelingo.session.domain;

import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.domain.Result;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.random.RandomGenerator;

/**
 * Chooses which <em>new</em> cards to introduce, so that a session is varied and fits the learner instead of walking
 * through a pack from its first line.
 *
 * <ul>
 *   <li><b>Own entries first.</b> What the learner wrote or imported is always introduced before starter material,
 *       in the order it was added.</li>
 *   <li><b>A mix of kinds.</b> Starter cards are drawn so that, over time, about 20 % are pictures, 35 % are phrases
 *       and the rest are words ({@link Mix#STANDARD}), and a batch of three or more always has at least one picture when
 *       there is one to show. When a kind has run out its share goes to the others.</li>
 *   <li><b>A moving difficulty.</b> The learner's recent answers give a {@linkplain #skill skill} between 0 and 1.
 *       Cards close to the matching {@linkplain #target target difficulty} are the likeliest, so a run of "easy" brings
 *       harder material and a run of mistakes brings simpler material. It is a preference, not a wall: anything can
 *       still turn up, which keeps sessions from being predictable.</li>
 *   <li><b>No runs.</b> The chosen cards are ordered so that the same kind never comes more than twice in a row.</li>
 * </ul>
 */
public final class NewCardPicker {

    /** What a card is like to study. */
    public enum Kind { WORD, PHRASE, IMAGE }

    /**
     * A card that could be introduced.
     *
     * @param own        written or imported by the learner (as opposed to starter material)
     * @param difficulty 0 (very simple) to 1 (very hard), see {@link #difficulty}
     */
    public record Option(long id, Kind kind, boolean own, double difficulty) {
    }

    /** Share of pictures and phrases among starter cards; the rest are words. */
    public record Mix(double image, double phrase) {
        public static final Mix STANDARD = new Mix(0.20, 0.35);

        public double word() {
            return 1 - image - phrase;
        }
    }

    /** How strongly the learner's recent answers count: each older answer weighs this much less. */
    static final double MEMORY = 0.88;
    /** The skill assumed before there is any history, worth {@value #PRIOR_WEIGHT} answers. */
    static final double PRIOR = 0.5;
    static final double PRIOR_WEIGHT = 1.2;
    /** How wide the band of preferred difficulties is. */
    static final double SPREAD = 0.2;
    /** Even a card far from the target keeps a little chance. */
    static final double FLOOR = 0.04;
    /** Longest run of one kind in the order the cards are shown. */
    static final int MAX_RUN = 2;
    /** From this many starter cards in a batch, one of them is always a picture (when any is left). */
    public static final int MIN_FOR_PICTURE = 3;

    private NewCardPicker() {
    }

    /** Word, phrase or picture. A card whose studied side has three words or more, or a long note, counts as a phrase. */
    public static Kind kindOf(EntryType type, int words) {
        return type == EntryType.IMAGE ? Kind.IMAGE : type == EntryType.NOTE || words >= 3 ? Kind.PHRASE : Kind.WORD;
    }

    /**
     * How hard a card is expected to be, from the CEFR level of its pack (0 for A1 … 5 for C2), the number of words and
     * the number of characters. Pictures have no text to measure, so only their level counts.
     */
    public static double difficulty(Kind kind, int levelIndex, int words, int characters) {
        double level = Math.min(Math.max(levelIndex, 0), 5) / 5.0;
        if (kind == Kind.IMAGE) {
            return 0.25 + 0.5 * level;
        }
        double length = clamp((characters - 4) / 60.0);
        double count = clamp((words - 1) / 7.0);
        return clamp(0.3 * level + 0.7 * (0.5 * length + 0.5 * count));
    }

    /** 0 (everything is a struggle) to 1 (everything is easy), weighting the latest answers most. Newest first. */
    public static double skill(List<Result> newestFirst) {
        double weighted = PRIOR * PRIOR_WEIGHT;
        double total = PRIOR_WEIGHT;
        double weight = 1;
        for (Result result : newestFirst) {
            weighted += weight * score(result);
            total += weight;
            weight *= MEMORY;
        }
        return weighted / total;
    }

    private static double score(Result result) {
        return switch (result) {
            case STRUGGLED -> 0;
            case HARD -> 0.4;
            case REMEMBERED -> 0.7;
            case EASY -> 1;
        };
    }

    /** The difficulty to aim at for a given skill: never the very bottom or top, so there is always some stretch or relief. */
    public static double target(double skill) {
        return 0.1 + 0.8 * clamp(skill);
    }

    /**
     * @param pool  every new card available, in the order the learner's own entries should be introduced
     * @param count how many to introduce
     * @return the chosen ids, in the order to show them
     */
    public static List<Long> pick(List<Option> pool, int count, double skill, Mix mix, RandomGenerator random) {
        List<Option> chosen = new ArrayList<>();
        List<Option> starter = new ArrayList<>();
        for (Option option : pool) {
            if (option.own()) {
                if (chosen.size() < count) {
                    chosen.add(option);
                }
            } else {
                starter.add(option);
            }
        }
        int slots = count - chosen.size();
        if (slots > 0 && !starter.isEmpty()) {
            chosen.addAll(drawStarter(starter, slots, target(skill), mix, random));
        }
        return spread(chosen, random).stream().map(Option::id).toList();
    }

    private static List<Option> drawStarter(List<Option> starter, int slots, double target, Mix mix, RandomGenerator random) {
        Map<Kind, List<Option>> byKind = new EnumMap<>(Kind.class);
        for (Kind kind : Kind.values()) {
            byKind.put(kind, new ArrayList<>());
        }
        starter.forEach(option -> byKind.get(option.kind()).add(option));

        // how many of each kind: the share times the slots, rounded at random so that small batches still average out
        Map<Kind, Integer> quota = new EnumMap<>(Kind.class);
        int pictures = stochasticRound(mix.image() * slots, random);
        if (slots >= MIN_FOR_PICTURE && !byKind.get(Kind.IMAGE).isEmpty()) {
            pictures = Math.max(pictures, 1); // never a whole batch without a picture
        }
        pictures = Math.min(pictures, slots);
        quota.put(Kind.IMAGE, pictures);
        quota.put(Kind.PHRASE, Math.min(stochasticRound(mix.phrase() * slots, random), slots - pictures));
        quota.put(Kind.WORD, Math.max(0, slots - quota.get(Kind.IMAGE) - quota.get(Kind.PHRASE)));

        List<Option> drawn = new ArrayList<>();
        int missing = 0;
        for (Kind kind : Kind.values()) {
            List<Option> taken = weightedSample(byKind.get(kind), quota.get(kind), target, random);
            drawn.addAll(taken);
            missing += quota.get(kind) - taken.size();
        }
        // a kind that ran out hands its share to the others: words first, then phrases, then pictures
        for (Kind kind : List.of(Kind.WORD, Kind.PHRASE, Kind.IMAGE)) {
            if (missing <= 0) {
                break;
            }
            List<Option> rest = new ArrayList<>(byKind.get(kind));
            rest.removeAll(drawn);
            List<Option> extra = weightedSample(rest, missing, target, random);
            drawn.addAll(extra);
            missing -= extra.size();
        }
        return drawn;
    }

    private static int stochasticRound(double value, RandomGenerator random) {
        int whole = (int) Math.floor(value);
        return random.nextDouble() < value - whole ? whole + 1 : whole;
    }

    /** Weighted sampling without replacement (Efraimidis–Spirakis): cards near the target difficulty are likelier. */
    private static List<Option> weightedSample(List<Option> from, int count, double target, RandomGenerator random) {
        if (count <= 0 || from.isEmpty()) {
            return List.of();
        }
        record Keyed(Option option, double key) {
        }
        List<Keyed> keyed = new ArrayList<>(from.size());
        for (Option option : from) {
            double distance = (option.difficulty() - target) / SPREAD;
            double weight = FLOOR + Math.exp(-0.5 * distance * distance);
            keyed.add(new Keyed(option, Math.pow(random.nextDouble(), 1 / weight)));
        }
        keyed.sort(Comparator.comparingDouble(Keyed::key).reversed());
        return keyed.stream().limit(count).map(Keyed::option).toList();
    }

    /**
     * Orders the cards: the learner's own ones keep their place at the front; starter cards are shuffled and then arranged so
     * that no kind repeats more than {@value #MAX_RUN} times in a row, when the mix allows it.
     */
    static List<Option> spread(List<Option> chosen, RandomGenerator random) {
        List<Option> own = new ArrayList<>();
        List<Option> shuffled = new ArrayList<>();
        for (Option option : chosen) {
            (option.own() ? own : shuffled).add(option);
        }
        java.util.Collections.shuffle(shuffled, random);
        return arrange(own, shuffled, Option::kind);
    }

    /**
     * Rearranges a finished session (due, new and extra cards together) so that no kind repeats more than
     * {@value #MAX_RUN} times in a row where an alternative exists further on. The order is otherwise untouched, so the
     * most valuable cards still come as early as the variety allows.
     */
    public static <T> List<T> breakRuns(List<T> ordered, Function<T, Kind> kind) {
        return arrange(List.of(), ordered, kind);
    }

    /** {@code first} stays as it is; then each next card is the first of {@code rest} that does not extend a run. */
    private static <T> List<T> arrange(List<T> first, List<T> rest, Function<T, Kind> kind) {
        List<T> pending = new ArrayList<>(rest);
        List<T> result = new ArrayList<>(first);
        while (!pending.isEmpty()) {
            int pick = 0;
            if (extendsRun(result, kind, kind.apply(pending.get(0)))) {
                for (int i = 1; i < pending.size(); i++) {
                    if (!extendsRun(result, kind, kind.apply(pending.get(i)))) {
                        pick = i;
                        break;
                    }
                }
            }
            result.add(pending.remove(pick));
        }
        return result;
    }

    /** Would one more card of this kind make a run longer than allowed? */
    private static <T> boolean extendsRun(List<T> result, Function<T, Kind> kind, Kind candidate) {
        if (result.size() < MAX_RUN) {
            return false;
        }
        for (int i = 1; i <= MAX_RUN; i++) {
            if (kind.apply(result.get(result.size() - i)) != candidate) {
                return false;
            }
        }
        return true;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
