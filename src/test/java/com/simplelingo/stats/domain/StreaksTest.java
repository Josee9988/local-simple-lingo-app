package com.simplelingo.stats.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StreaksTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 20);

    /** Days studied, counted back from today: 0 is today, 1 is yesterday... */
    private static List<LocalDate> ago(int... offsets) {
        return IntStream.of(offsets).mapToObj(TODAY::minusDays).toList();
    }

    private static List<LocalDate> run(int fromAgo, int toAgo) {
        List<LocalDate> days = new ArrayList<>();
        for (int i = fromAgo; i >= toAgo; i--) {
            days.add(TODAY.minusDays(i));
        }
        return days;
    }

    @Test
    void noDaysNoStreak() {
        assertThat(Streaks.compute(List.of(), TODAY)).isEqualTo(new Streaks.Result(0, 0, 0));
    }

    @Test
    void todayOpenDoesNotBreakTheStreak() {
        assertThat(Streaks.compute(ago(3, 2, 1), TODAY).current()).isEqualTo(3);
        assertThat(Streaks.compute(ago(3, 2, 1, 0), TODAY).current()).isEqualTo(4);
    }

    @Test
    void aMissedDayWithoutAFreezeEndsIt() {
        var result = Streaks.compute(ago(5, 4, 3, 1), TODAY);
        assertThat(result.current()).isEqualTo(1);
        assertThat(result.longest()).isEqualTo(3);
        assertThat(Streaks.compute(ago(5, 4, 3), TODAY).current()).isZero();
    }

    @Test
    void sevenDaysInARowEarnAFreezeThatCoversOneMissedDay() {
        // 7 days, one missed, then 3 more
        List<LocalDate> days = new ArrayList<>(run(11, 5));
        days.addAll(run(3, 1));
        var result = Streaks.compute(days, TODAY);
        assertThat(result.current()).isEqualTo(10);
        assertThat(result.freezes()).isZero();
        assertThat(result.longest()).isEqualTo(10);
    }

    @Test
    void aSecondMissedDayInARowBreaksItAgain() {
        List<LocalDate> days = new ArrayList<>(run(12, 6));
        days.addAll(run(3, 1));
        var result = Streaks.compute(days, TODAY);
        assertThat(result.current()).isEqualTo(3);
        assertThat(result.longest()).isEqualTo(7);
    }

    @Test
    void atMostTwoFreezesAreKept() {
        var result = Streaks.compute(run(29, 0), TODAY);
        assertThat(result.current()).isEqualTo(30);
        assertThat(result.freezes()).isEqualTo(Streaks.MAX_FREEZES);
    }

    @Test
    void freezesInHandKeepCoveringAfterwards() {
        // 14 days in a row (two freezes), then two missed days and back today
        List<LocalDate> days = new ArrayList<>(run(16, 3));
        days.add(TODAY);
        var result = Streaks.compute(days, TODAY);
        assertThat(result.current()).isEqualTo(15);
        assertThat(result.freezes()).isZero();
    }
}
