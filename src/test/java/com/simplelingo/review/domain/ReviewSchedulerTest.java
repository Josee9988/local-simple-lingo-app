package com.simplelingo.review.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.simplelingo.entry.domain.EntryType;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ReviewSchedulerTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final Instant START = LocalDate.of(2026, 3, 10).atTime(9, 0).atZone(ZONE).toInstant();

    private final ReviewScheduler scheduler = new ReviewScheduler(SchedulerSettings.defaults(), ZONE);

    private CardSchedule fresh() {
        return CardSchedule.fresh(START);
    }

    /** Remembers a card every time it comes due, returning the schedule after {@code reviews} reviews. */
    private CardSchedule rememberRepeatedly(int reviews) {
        CardSchedule schedule = fresh();
        Instant now = START;
        for (int i = 0; i < reviews; i++) {
            schedule = scheduler.review(schedule, EntryType.CARD, Result.REMEMBERED, now);
            now = schedule.dueAt().plus(Duration.ofHours(10));
        }
        return schedule;
    }

    @Test
    void newCardsStartForwardAndInCheckbox() {
        CardSchedule card = fresh();
        assertThat(card.state()).isEqualTo(CardState.NEW);
        assertThat(card.nextDirection()).isEqualTo(Direction.FORWARD);
        assertThat(card.level()).isEqualTo(ExerciseLevel.CHECKBOX);
        assertThat(card.memory()).isNull();
    }

    @Test
    void rememberingANewCardGraduatesItToTheNextDays() {
        CardSchedule after = scheduler.review(fresh(), EntryType.CARD, Result.REMEMBERED, START);
        assertThat(after.state()).isEqualTo(CardState.REVIEW);
        assertThat(after.streak()).isEqualTo(1);
        assertThat(after.lapses()).isZero();
        assertThat(after.dueAt()).isEqualTo(LocalDate.of(2026, 3, 13).atStartOfDay(ZONE).toInstant());
    }

    @Test
    void failingANewCardRetestsItAfterTheLearningStep() {
        CardSchedule after = scheduler.review(fresh(), EntryType.CARD, Result.STRUGGLED, START);
        assertThat(after.state()).isEqualTo(CardState.LEARNING);
        assertThat(after.dueAt()).isEqualTo(START.plus(Duration.ofMinutes(10)));
        assertThat(after.lapses()).isZero();
        assertThat(after.streak()).isZero();
    }

    @Test
    void directionAlternatesAfterEveryReviewAndAFailedCardComesBackTheOtherWay() {
        CardSchedule first = scheduler.review(fresh(), EntryType.CARD, Result.STRUGGLED, START);
        assertThat(first.nextDirection()).isEqualTo(Direction.BACKWARD);

        CardSchedule second = scheduler.review(first, EntryType.CARD, Result.REMEMBERED, first.dueAt());
        assertThat(second.nextDirection()).isEqualTo(Direction.FORWARD);

        CardSchedule third = scheduler.review(second, EntryType.CARD, Result.STRUGGLED, second.dueAt());
        assertThat(third.nextDirection()).isEqualTo(Direction.BACKWARD);
    }

    @Test
    void forgettingAGraduatedCardCountsALapseAndRelearns() {
        CardSchedule graduated = scheduler.review(fresh(), EntryType.CARD, Result.REMEMBERED, START);
        Instant due = graduated.dueAt().plus(Duration.ofHours(8));

        CardSchedule lapsed = scheduler.review(graduated, EntryType.CARD, Result.STRUGGLED, due);

        assertThat(lapsed.state()).isEqualTo(CardState.RELEARNING);
        assertThat(lapsed.lapses()).isEqualTo(1);
        assertThat(lapsed.streak()).isZero();
        assertThat(lapsed.dueAt()).isEqualTo(due.plus(Duration.ofMinutes(10)));
        assertThat(lapsed.stability()).isLessThanOrEqualTo(graduated.stability());
    }

    @Test
    void successfulReviewsPushTheDueDateFurtherAndFurther() {
        CardSchedule one = rememberRepeatedly(1);
        CardSchedule three = rememberRepeatedly(3);
        CardSchedule five = rememberRepeatedly(5);
        assertThat(three.dueAt()).isAfter(one.dueAt());
        assertThat(five.dueAt()).isAfter(three.dueAt());
        assertThat(five.stability()).isGreaterThan(three.stability());
    }

    @Test
    void intervalsAreCapped() {
        SchedulerSettings capped = new SchedulerSettings(0.9, 10, Duration.ofMinutes(10), 7, 2);
        ReviewScheduler cappedScheduler = new ReviewScheduler(capped, ZONE);
        CardSchedule schedule = fresh();
        Instant now = START;
        for (int i = 0; i < 12; i++) {
            schedule = cappedScheduler.review(schedule, EntryType.CARD, Result.REMEMBERED, now);
            now = schedule.dueAt().plus(Duration.ofHours(1));
        }
        assertThat(Duration.between(now.minus(Duration.ofHours(1)), schedule.dueAt()).toDays()).isLessThanOrEqualTo(10);
        assertThat(schedule.dueAt()).isBeforeOrEqualTo(schedule.lastReviewedAt().plus(Duration.ofDays(11)));
    }

    @Test
    void dueDatesLandOnTheStartOfALocalDay() {
        CardSchedule after = rememberRepeatedly(3);
        assertThat(after.dueAt().atZone(ZONE).toLocalTime()).isEqualTo(java.time.LocalTime.MIDNIGHT);
    }

    @Test
    void shortCardsEarnTypingOnlyAfterEnoughStabilityAndStreak() {
        CardSchedule first = rememberRepeatedly(1);
        assertThat(first.level()).isEqualTo(ExerciseLevel.CHECKBOX);

        CardSchedule mature = rememberRepeatedly(5);
        assertThat(mature.stability()).isGreaterThanOrEqualTo(7.0);
        assertThat(mature.streak()).isGreaterThanOrEqualTo(2);
        assertThat(mature.level()).isEqualTo(ExerciseLevel.TYPING);
    }

    @Test
    void failingDropsBackToCheckbox() {
        CardSchedule mature = rememberRepeatedly(5);
        assertThat(mature.level()).isEqualTo(ExerciseLevel.TYPING);

        CardSchedule failed = scheduler.review(mature, EntryType.CARD, Result.STRUGGLED, mature.dueAt());

        assertThat(failed.level()).isEqualTo(ExerciseLevel.CHECKBOX);
        assertThat(failed.streak()).isZero();
    }

    @Test
    void notesNeverReachTyping() {
        CardSchedule schedule = fresh();
        Instant now = START;
        for (int i = 0; i < 8; i++) {
            schedule = scheduler.review(schedule, EntryType.NOTE, Result.REMEMBERED, now);
            assertThat(schedule.level()).isEqualTo(ExerciseLevel.CHECKBOX);
            now = schedule.dueAt().plus(Duration.ofHours(1));
        }
    }

    @Test
    void retrievabilityIsOneForNewCardsAndDecaysAfterReviewing() {
        assertThat(scheduler.retrievability(fresh(), START)).isEqualTo(1.0);
        CardSchedule reviewed = scheduler.review(fresh(), EntryType.CARD, Result.REMEMBERED, START);
        double soon = scheduler.retrievability(reviewed, START.plus(Duration.ofDays(1)));
        double later = scheduler.retrievability(reviewed, START.plus(Duration.ofDays(10)));
        assertThat(soon).isGreaterThan(later);
    }

    @Test
    void reviewingAfterMidnightNeverTakesTheSameDayPath() {
        // Reviewed at 23:00, due the next midnight: only an hour elapsed, but a calendar day passed.
        Instant lateNight = LocalDate.of(2026, 3, 10).atTime(23, 0).atZone(ZONE).toInstant();
        CardSchedule graduated = scheduler.review(fresh(), EntryType.CARD, Result.REMEMBERED, lateNight);
        Instant justAfterMidnight = LocalDate.of(2026, 3, 13).atTime(0, 5).atZone(ZONE).toInstant();
        CardSchedule next = scheduler.review(graduated, EntryType.CARD, Result.REMEMBERED, justAfterMidnight);
        assertThat(next.stability()).isGreaterThan(graduated.stability());
    }

    @Test
    void easyPushesTheNextReviewFurtherThanGoodAndHardLess() {
        CardSchedule graduated = scheduler.review(fresh(), EntryType.CARD, Result.REMEMBERED, START);
        Instant due = graduated.dueAt().plus(Duration.ofHours(1));

        CardSchedule hard = scheduler.review(graduated, EntryType.CARD, Result.HARD, due);
        CardSchedule good = scheduler.review(graduated, EntryType.CARD, Result.REMEMBERED, due);
        CardSchedule easy = scheduler.review(graduated, EntryType.CARD, Result.EASY, due);

        assertThat(hard.stability()).isLessThan(good.stability());
        assertThat(good.stability()).isLessThan(easy.stability());
        assertThat(easy.dueAt()).isAfter(good.dueAt());
    }

    @Test
    void easyOnTheFirstReviewStartsFarAhead() {
        CardSchedule easy = scheduler.review(fresh(), EntryType.CARD, Result.EASY, START);
        CardSchedule good = scheduler.review(fresh(), EntryType.CARD, Result.REMEMBERED, START);
        assertThat(easy.dueAt()).isAfter(good.dueAt().plus(Duration.ofDays(7)));
    }

    @Test
    void hardCountsAsASuccessForTheStreakAndTheCardStaysGraduated() {
        CardSchedule graduated = scheduler.review(fresh(), EntryType.CARD, Result.REMEMBERED, START);
        CardSchedule hard = scheduler.review(graduated, EntryType.CARD, Result.HARD, graduated.dueAt());
        assertThat(hard.state()).isEqualTo(CardState.REVIEW);
        assertThat(hard.streak()).isEqualTo(2);
        assertThat(hard.lapses()).isZero();
    }

    @Test
    void aSecondReviewOnTheSameDayDoesNotInflateStability() {
        CardSchedule first = scheduler.review(fresh(), EntryType.CARD, Result.REMEMBERED, START);
        CardSchedule sameDay = scheduler.review(first, EntryType.CARD, Result.REMEMBERED, START.plus(Duration.ofHours(2)));
        CardSchedule nextDay = scheduler.review(first, EntryType.CARD, Result.REMEMBERED, START.plus(Duration.ofDays(1)));
        assertThat(sameDay.stability()).isLessThan(nextDay.stability());
    }

    @Test
    void resultsMapToSuccess() {
        assertThat(Result.STRUGGLED.isSuccess()).isFalse();
        assertThat(Result.HARD.isSuccess()).isTrue();
        assertThat(Result.REMEMBERED.isSuccess()).isTrue();
        assertThat(Result.EASY.isSuccess()).isTrue();
    }
}
