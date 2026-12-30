package com.simplelingo.stats.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Set;

/**
 * Consecutive days studied, with a little mercy: every {@value #EARN_EVERY} days in a row earns a freeze (two can be kept), and a
 * freeze quietly covers a day you missed, so one bad day does not erase weeks. Today never breaks anything: you still have it.
 */
public final class Streaks {

    public static final int EARN_EVERY = 7;
    public static final int MAX_FREEZES = 2;

    /**
     * @param current the run you are on (a covered day neither counts nor breaks it)
     * @param longest the best run in the days given
     * @param freezes freezes in hand
     */
    public record Result(int current, int longest, int freezes) {
    }

    private Streaks() {
    }

    public static Result compute(Collection<LocalDate> days, LocalDate today) {
        Set<LocalDate> studied = Set.copyOf(days);
        if (studied.isEmpty()) {
            return new Result(0, 0, 0);
        }
        LocalDate first = studied.stream().min(LocalDate::compareTo).orElseThrow();
        int streak = 0;
        int longest = 0;
        int freezes = 0;
        for (LocalDate day = first; !day.isAfter(today); day = day.plusDays(1)) {
            if (studied.contains(day)) {
                streak++;
                if (streak % EARN_EVERY == 0 && freezes < MAX_FREEZES) {
                    freezes++;
                }
                longest = Math.max(longest, streak);
            } else if (!day.equals(today)) {
                if (freezes > 0) {
                    freezes--;
                } else {
                    streak = 0;
                }
            }
        }
        return new Result(streak, longest, freezes);
    }
}
