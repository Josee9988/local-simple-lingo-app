package com.simplelingo.session.domain;

import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.ExerciseLevel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/**
 * Chooses which cards go into a session when time, not card count, is the scarce thing.
 *
 * <p>A daily quiz should take a minute or two. Each card has an estimated <em>cost</em> in seconds (a word
 * is quick, a typed answer slower, a note or a photo slowest) and a <em>value</em>: how much it helps to
 * see it now. The planner spends the time budget in three passes, always preferring the best value per second:
 * <ol>
 *   <li><b>Due cards.</b> Their value grows with the risk of having forgotten them ({@code 1 - recall}),
 *       with their difficulty and with how often they were failed. A card failed minutes ago and now in a
 *       learning step gets a large bonus: the first repetitions are the ones that make it stick.</li>
 *   <li><b>New cards</b>, up to the allowance, so there is always some progress without burying you.</li>
 *   <li><b>Spare time</b> goes to weak spots, then to cards about to be due (practising early is cheap
 *       insurance and FSRS accounts for it).</li>
 * </ol>
 * The result is then <em>interleaved</em>: new cards are spread between due ones instead of arriving in a block,
 * and the session always contains at least {@code minCards} when anything exists, however slow they are.
 *
 * <p>Two rules keep the quiz from becoming a loop of the same cards:
 * <ul>
 *   <li><b>New cards are never starved.</b> A pile of due cards cannot push out the first {@code minNew} new ones:
 *       their places (and their time) are reserved before the due cards are chosen.</li>
 *   <li><b>Cards in a learning step are spaced out.</b> Words you just failed are all due again within minutes, so
 *       left alone they would fill every session. At most {@code learningShare} of a quiz can be such cards; the rest
 *       wait for a later one. With a random source, which of the equally urgent ones are chosen varies a little, so it
 *       feels natural instead of repeating the same list.</li>
 * </ul>
 */
public final class SessionPlanner {

    /** Value of a new card. */
    static final double NEW_VALUE = 0.2;
    /** Every due card is worth at least this much, so due always outranks new and optional ones. */
    static final double DUE_BASE = 0.15;
    /** Bonus for a card in a learning step: the repetitions right after a failure matter most. */
    static final double LEARNING_BONUS = 0.6;

    private SessionPlanner() {
    }

    /**
     * A card that could go into the session.
     *
     * @param retrievability probability of remembering it right now, 0 to 1
     * @param difficulty     FSRS difficulty, 1 to 10 (ignored while new)
     */
    public record Candidate(long id, CardState state, EntryType type, ExerciseLevel level,
                            double retrievability, double difficulty, int reviews, int failures) {

        double failureRate() {
            return reviews == 0 ? 0 : (double) failures / reviews;
        }
    }

    /** The candidates by origin. A card must appear in one pool only. */
    public record Pools(List<Candidate> due, List<Candidate> fresh, List<Candidate> weak, List<Candidate> upcoming) {
        public static Pools of(List<Candidate> due, List<Candidate> fresh, List<Candidate> weak, List<Candidate> upcoming) {
            return new Pools(due, fresh, weak, upcoming);
        }
    }

    /**
     * @param budgetSeconds time to spend; {@code Integer.MAX_VALUE} for "as many as {@code maxCards}"
     * @param minCards      taken regardless of time, when available
     * @param maxCards      hard cap
     * @param maxNew        how many new cards are allowed
     * @param minNew        new cards whose places are reserved, when there are that many (never more than {@code maxNew})
     * @param learningShare largest share of {@code maxCards} that cards in a learning step may take (1 means no limit)
     */
    public record Settings(int budgetSeconds, int minCards, int maxCards, int maxNew, int minNew, double learningShare) {

        /** No reserved places for new cards and no limit on cards in a learning step. */
        public Settings(int budgetSeconds, int minCards, int maxCards, int maxNew) {
            this(budgetSeconds, minCards, maxCards, maxNew, 0, 1.0);
        }
    }

    /** Estimated seconds to study a card. */
    public static double cost(Candidate card) {
        double base = switch (card.type()) {
            case CARD -> card.level() == ExerciseLevel.TYPING ? 12 : 7;
            case NOTE, IMAGE -> 15;
        };
        return card.state() == CardState.NEW ? base + 4 : base;
    }

    /** How much seeing a due card now is worth. */
    public static double urgency(Candidate card) {
        double risk = Math.max(1 - card.retrievability(), 0.1);
        double hardness = 1 + 0.4 * (Math.max(card.difficulty(), 1) - 1) / 9;
        double trouble = 1 + card.failureRate();
        double learning = card.state().isShortTerm() ? LEARNING_BONUS : 0;
        return DUE_BASE + risk * hardness * trouble + learning;
    }

    /** Returns the ids to study, in the order to study them (no randomness: the same pools always give the same plan). */
    public static List<Long> plan(Pools pools, Settings settings) {
        return plan(pools, settings, null);
    }

    /** As {@link #plan(Pools, Settings)}; with a random source the choice among similar cards and their order vary a little. */
    public static List<Long> plan(Pools pools, Settings settings, RandomGenerator random) {
        Set<Long> seen = new HashSet<>();
        Spender spender = new Spender(settings);
        List<Candidate> chosenDue = new ArrayList<>();
        List<Candidate> chosenFresh = new ArrayList<>();
        List<Candidate> chosenExtra = new ArrayList<>();
        List<Candidate> due = distinct(pools.due(), seen);
        List<Candidate> fresh = distinct(pools.fresh(), seen);

        // the first new cards have their place (and time) kept, so a heap of due cards cannot push every new one out
        int reserved = Math.min(Math.min(settings.minNew(), settings.maxNew()), Math.min(fresh.size(), settings.maxCards()));
        spender.reserve(fresh.subList(0, reserved));

        int learningAllowed = settings.learningShare() >= 1 ? Integer.MAX_VALUE : Math.max(1, (int) Math.ceil(settings.learningShare() * settings.maxCards()));
        List<Candidate> postponed = new ArrayList<>();
        for (Candidate card : byDensity(due, SessionPlanner::urgency, random)) {
            if (card.state().isShortTerm() && countShortTerm(chosenDue) >= learningAllowed) {
                postponed.add(card); // a later quiz will see it: not every word you failed has to come back right away
            } else if (spender.offer(card)) {
                chosenDue.add(card);
            }
        }
        spender.release();
        for (int i = 0; i < fresh.size() && chosenFresh.size() < settings.maxNew(); i++) {
            Candidate card = fresh.get(i);
            if (i < reserved ? spender.force(card) : spender.offer(card)) {
                chosenFresh.add(card);
            }
        }
        for (Candidate card : byDensity(distinct(pools.weak(), seen), c -> (1 - c.retrievability()) * 0.6, random)) {
            if (spender.offer(card)) {
                chosenExtra.add(card);
            }
        }
        for (Candidate card : byDensity(distinct(pools.upcoming(), seen), c -> (1 - c.retrievability()) * 0.5, random)) {
            if (spender.offer(card)) {
                chosenExtra.add(card);
            }
        }
        // only when the quiz would be too short do the postponed ones come back anyway
        for (Candidate card : postponed) {
            if (spender.taken() < settings.minCards() && spender.offer(card)) {
                chosenDue.add(card);
            }
        }
        chosenDue.sort(Comparator.comparingDouble((Candidate c) -> -urgency(c))); // the least remembered first, whatever the nudges decided
        return interleave(chosenDue, chosenFresh, chosenExtra);
    }

    private static long countShortTerm(List<Candidate> cards) {
        return cards.stream().filter(c -> c.state().isShortTerm()).count();
    }

    /** Due cards in order of value, a new card after every second one, then whatever time was left over. */
    private static List<Long> interleave(List<Candidate> due, List<Candidate> fresh, List<Candidate> extras) {
        List<Long> ordered = new ArrayList<>();
        int nextFresh = 0;
        for (int i = 0; i < due.size(); i++) {
            ordered.add(due.get(i).id());
            if (i % 2 == 1 && nextFresh < fresh.size()) {
                ordered.add(fresh.get(nextFresh++).id());
            }
        }
        while (nextFresh < fresh.size()) {
            ordered.add(fresh.get(nextFresh++).id());
        }
        extras.forEach(c -> ordered.add(c.id()));
        return ordered;
    }

    private static List<Candidate> distinct(List<Candidate> cards, Set<Long> seen) {
        List<Candidate> unique = new ArrayList<>();
        for (Candidate card : cards) {
            if (seen.add(card.id())) {
                unique.add(card);
            }
        }
        return unique;
    }

    /** Best value per second first; ties keep their original order. With a random source each card's value is nudged by up to ±15 % when choosing. */
    private static List<Candidate> byDensity(List<Candidate> cards, ToDoubleFunction<Candidate> value, RandomGenerator random) {
        java.util.Map<Candidate, Double> density = new java.util.IdentityHashMap<>();
        for (Candidate card : cards) {
            double noise = random == null ? 1 : 0.85 + 0.3 * random.nextDouble();
            density.put(card, noise * value.applyAsDouble(card) / cost(card));
        }
        List<Candidate> sorted = new ArrayList<>(cards);
        sorted.sort(Comparator.comparingDouble((Candidate c) -> -density.get(c)));
        return sorted;
    }

    /** Hands out the time budget. */
    private static final class Spender {
        private final Settings settings;
        private int taken;
        private double spent;
        private int reservedPlaces;
        private double reservedSeconds;

        Spender(Settings settings) {
            this.settings = settings;
        }

        int taken() {
            return taken;
        }

        /** Keeps the places and the time of these cards free until {@link #release()}. */
        void reserve(List<Candidate> cards) {
            reservedPlaces = cards.size();
            reservedSeconds = cards.stream().mapToDouble(SessionPlanner::cost).sum();
        }

        void release() {
            reservedPlaces = 0;
            reservedSeconds = 0;
        }

        /** Takes the card if the session still has room for it. */
        boolean offer(Candidate card) {
            if (taken + reservedPlaces >= settings.maxCards()) {
                return false;
            }
            double cost = cost(card);
            boolean mustTake = taken < settings.minCards();
            if (!mustTake && spent + reservedSeconds + cost > settings.budgetSeconds()) {
                return false;
            }
            taken++;
            spent += cost;
            return true;
        }

        /** Takes a reserved card whatever the time left, as long as the hard cap allows. */
        boolean force(Candidate card) {
            if (taken >= settings.maxCards()) {
                return false;
            }
            taken++;
            spent += cost(card);
            return true;
        }
    }
}
