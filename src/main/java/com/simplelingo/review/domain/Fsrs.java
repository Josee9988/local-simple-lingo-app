package com.simplelingo.review.domain;

/**
 * FSRS-5 memory model (Free Spaced Repetition Scheduler) with the published default weights.
 * Pure maths: no clock, no persistence, no framework.
 *
 * <p>Notation: S = stability, D = difficulty, R = retrievability, G = grade (1..4), t = elapsed days.
 */
public final class Fsrs {

    /** Default parameters of FSRS-5. */
    static final double[] DEFAULT_WEIGHTS = {
            0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192,
            1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621
    };

    private static final double DECAY = -0.5;
    private static final double FACTOR = 19.0 / 81.0;
    private static final double MIN_STABILITY = 0.01;
    private static final double MIN_DIFFICULTY = 1.0;
    private static final double MAX_DIFFICULTY = 10.0;

    private final double[] w;
    private final double desiredRetention;

    public Fsrs(double desiredRetention) {
        this(DEFAULT_WEIGHTS, desiredRetention);
    }

    public Fsrs(double[] weights, double desiredRetention) {
        if (weights.length != DEFAULT_WEIGHTS.length) {
            throw new IllegalArgumentException("FSRS-5 needs " + DEFAULT_WEIGHTS.length + " weights");
        }
        if (desiredRetention <= 0 || desiredRetention >= 1) {
            throw new IllegalArgumentException("desiredRetention must be in (0, 1)");
        }
        this.w = weights.clone();
        this.desiredRetention = desiredRetention;
    }

    /** Probability of recalling a card after {@code elapsedDays} given its stability. */
    public double retrievability(double elapsedDays, double stability) {
        return Math.pow(1 + FACTOR * Math.max(elapsedDays, 0) / stability, DECAY);
    }

    /** Days until the recall probability falls to the desired retention. */
    public double intervalDays(double stability) {
        return stability / FACTOR * (Math.pow(desiredRetention, 1 / DECAY) - 1);
    }

    /** Memory state after the very first review of a card. */
    public MemoryState initial(Rating rating) {
        return new MemoryState(
                Math.max(w[rating.value() - 1], MIN_STABILITY),
                clampDifficulty(initialDifficulty(rating)));
    }

    /** Memory state after reviewing a card that already has one. */
    public MemoryState next(MemoryState current, double elapsedDays, Rating rating) {
        double s = current.stability();
        double d = current.difficulty();
        double r = retrievability(elapsedDays, s);
        double newDifficulty = nextDifficulty(d, rating);
        double newStability;
        if (elapsedDays < 1) {
            newStability = shortTermStability(s, rating);
        } else if (rating == Rating.AGAIN) {
            newStability = stabilityAfterForgetting(s, d, r);
        } else {
            newStability = stabilityAfterRecall(s, d, r, rating);
        }
        return new MemoryState(Math.max(newStability, MIN_STABILITY), newDifficulty);
    }

    private double initialDifficulty(Rating rating) {
        return w[4] - Math.exp(w[5] * (rating.value() - 1)) + 1;
    }

    private double nextDifficulty(double d, Rating rating) {
        double delta = -w[6] * (rating.value() - 3);
        double damped = d + delta * (MAX_DIFFICULTY - d) / 9.0;
        double meanReverted = w[7] * initialDifficulty(Rating.EASY) + (1 - w[7]) * damped;
        return clampDifficulty(meanReverted);
    }

    private double stabilityAfterRecall(double s, double d, double r, Rating rating) {
        double hardPenalty = rating == Rating.HARD ? w[15] : 1;
        double easyBonus = rating == Rating.EASY ? w[16] : 1;
        double growth = Math.exp(w[8]) * (11 - d) * Math.pow(s, -w[9])
                * (Math.exp(w[10] * (1 - r)) - 1) * hardPenalty * easyBonus;
        return s * (1 + growth);
    }

    private double stabilityAfterForgetting(double s, double d, double r) {
        double forgotten = w[11] * Math.pow(d, -w[12]) * (Math.pow(s + 1, w[13]) - 1) * Math.exp(w[14] * (1 - r));
        return Math.min(forgotten, s);
    }

    private double shortTermStability(double s, Rating rating) {
        double increase = Math.exp(w[17] * (rating.value() - 3 + w[18]));
        if (rating.value() >= Rating.GOOD.value()) {
            increase = Math.max(increase, 1.0);
        }
        return s * increase;
    }

    private static double clampDifficulty(double d) {
        return Math.min(Math.max(d, MIN_DIFFICULTY), MAX_DIFFICULTY);
    }
}
