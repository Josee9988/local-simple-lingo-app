package com.simplelingo.review.domain;

import java.time.LocalDate;
import java.util.function.ToIntFunction;

/**
 * Spreads reviews over the calendar. Spaced repetition tends to pile cards up on the same days
 * (everything you imported together comes due together). Moving a due date a little costs almost
 * nothing in retention, so each date is picked, within a small tolerance around the ideal one,
 * on the day with the fewest cards already due.
 */
public final class LoadBalancer {

    private LoadBalancer() {
    }

    /** How many days either side of the ideal date may be used for an interval of this length. */
    public static int toleranceDays(long intervalDays) {
        if (intervalDays < 3) {
            return 0;
        }
        if (intervalDays <= 7) {
            return 1;
        }
        if (intervalDays <= 20) {
            return 2;
        }
        return (int) Math.min(7, Math.max(3, Math.round(intervalDays * 0.05)));
    }

    /**
     * Least busy day within {@code ideal ± tolerance}, never before {@code earliest} nor after {@code latest}.
     * Ties go to the day closest to the ideal one, then to the earlier day (a little early is safer than late).
     */
    public static LocalDate pick(LocalDate ideal, int tolerance, LocalDate earliest, LocalDate latest,
                                 ToIntFunction<LocalDate> load) {
        LocalDate best = null;
        int bestLoad = Integer.MAX_VALUE;
        int bestOffset = 0;
        for (int offset = -tolerance; offset <= tolerance; offset++) {
            LocalDate day = ideal.plusDays(offset);
            if (day.isBefore(earliest) || day.isAfter(latest)) {
                continue;
            }
            int dayLoad = load.applyAsInt(day);
            // Offsets are visited from the earliest day, so on a full tie the earlier day is kept.
            boolean better = best == null
                    || dayLoad < bestLoad
                    || (dayLoad == bestLoad && Math.abs(offset) < Math.abs(bestOffset));
            if (better) {
                best = day;
                bestLoad = dayLoad;
                bestOffset = offset;
            }
        }
        return best != null ? best : ideal;
    }
}
