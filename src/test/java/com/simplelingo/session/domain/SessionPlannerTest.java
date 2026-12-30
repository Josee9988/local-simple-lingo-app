package com.simplelingo.session.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.ExerciseLevel;
import com.simplelingo.session.domain.SessionPlanner.Candidate;
import com.simplelingo.session.domain.SessionPlanner.Pools;
import com.simplelingo.session.domain.SessionPlanner.Settings;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class SessionPlannerTest {

    private static final Settings QUIZ = new Settings(90, 3, 12, 5);

    private static Candidate due(long id, double recall) {
        return new Candidate(id, CardState.REVIEW, EntryType.CARD, ExerciseLevel.CHECKBOX, recall, 5, 4, 0);
    }

    private static Candidate fresh(long id) {
        return new Candidate(id, CardState.NEW, EntryType.CARD, ExerciseLevel.CHECKBOX, 1.0, 5, 0, 0);
    }

    private static Candidate of(long id, CardState state, EntryType type, ExerciseLevel level, double recall) {
        return new Candidate(id, state, type, level, recall, 5, 3, 0);
    }

    private static Pools pools(List<Candidate> due, List<Candidate> fresh) {
        return Pools.of(due, fresh, List.of(), List.of());
    }

    @Test
    void costsReflectHowLongEachKindOfCardTakes() {
        assertThat(SessionPlanner.cost(due(1, 0.9))).isEqualTo(7);
        assertThat(SessionPlanner.cost(of(1, CardState.REVIEW, EntryType.CARD, ExerciseLevel.TYPING, 0.9))).isEqualTo(12);
        assertThat(SessionPlanner.cost(of(1, CardState.REVIEW, EntryType.NOTE, ExerciseLevel.CHECKBOX, 0.9))).isEqualTo(15);
        assertThat(SessionPlanner.cost(of(1, CardState.REVIEW, EntryType.IMAGE, ExerciseLevel.CHECKBOX, 0.9))).isEqualTo(15);
        assertThat(SessionPlanner.cost(fresh(1))).as("new cards take longer: you have to read them").isEqualTo(11);
    }

    @Test
    void theQuizStaysWithinTheTimeBudget() {
        List<Candidate> many = IntStream.rangeClosed(1, 40).mapToObj(i -> due(i, 0.85)).toList();
        List<Long> plan = SessionPlanner.plan(pools(many, List.of()), QUIZ);
        assertThat(plan).hasSize(12); // capped by maxCards (12 x 7s = 84s fits in 90s)

        List<Candidate> notes = IntStream.rangeClosed(1, 40).mapToObj(i -> of(i, CardState.REVIEW, EntryType.NOTE, ExerciseLevel.CHECKBOX, 0.85)).toList();
        assertThat(SessionPlanner.plan(pools(notes, List.of()), QUIZ)).as("15s notes: 6 fit in 90s").hasSize(6);
    }

    @Test
    void theMostForgottenCardsComeFirstWhenNotEverythingFits() {
        Candidate nearlyForgotten = due(1, 0.40);
        Candidate fine = due(2, 0.90);
        Candidate alsoFine = due(3, 0.89);
        Candidate forgotten = due(4, 0.55);
        List<Long> plan = SessionPlanner.plan(pools(List.of(fine, alsoFine, forgotten, nearlyForgotten), List.of()), new Settings(90, 1, 2, 5));
        assertThat(plan).containsExactly(1L, 4L);
    }

    @Test
    void aCardFailedMinutesAgoOutranksOneThatIsMerelyDue() {
        Candidate relearning = of(1, CardState.RELEARNING, EntryType.CARD, ExerciseLevel.CHECKBOX, 0.95);
        Candidate overdue = due(2, 0.80);
        assertThat(SessionPlanner.urgency(relearning)).isGreaterThan(SessionPlanner.urgency(overdue));
        assertThat(SessionPlanner.plan(pools(List.of(overdue, relearning), List.of()), new Settings(90, 1, 1, 5))).containsExactly(1L);
    }

    @Test
    void harderAndOftenFailedCardsAreMoreUrgent() {
        Candidate easy = new Candidate(1, CardState.REVIEW, EntryType.CARD, ExerciseLevel.CHECKBOX, 0.8, 2, 10, 0);
        Candidate hard = new Candidate(2, CardState.REVIEW, EntryType.CARD, ExerciseLevel.CHECKBOX, 0.8, 9, 10, 0);
        Candidate failing = new Candidate(3, CardState.REVIEW, EntryType.CARD, ExerciseLevel.CHECKBOX, 0.8, 2, 10, 6);
        assertThat(SessionPlanner.urgency(hard)).isGreaterThan(SessionPlanner.urgency(easy));
        assertThat(SessionPlanner.urgency(failing)).isGreaterThan(SessionPlanner.urgency(easy));
    }

    @Test
    void everyDueCardIsWorthMoreThanTheFirstNewOne() {
        Candidate barelyDue = due(1, 0.90);
        assertThat(SessionPlanner.urgency(barelyDue)).isGreaterThan(SessionPlanner.NEW_VALUE);
    }

    @Test
    void dueCardsGetTheTimeBeforeNewOnes() {
        List<Candidate> due = IntStream.rangeClosed(1, 9).mapToObj(i -> due(i, 0.85)).toList(); // 63s
        List<Candidate> news = List.of(fresh(100), fresh(101), fresh(102));                          // 11s each
        List<Long> plan = SessionPlanner.plan(pools(due, news), new Settings(90, 3, 12, 5));
        assertThat(plan).containsAll(due.stream().map(Candidate::id).toList());
        assertThat(plan.stream().filter(id -> id >= 100)).hasSize(2); // 63 + 22 = 85s; a third would be 96s
    }

    @Test
    void newCardsAreSpreadBetweenDueOnesInsteadOfArrivingInABlock() {
        List<Candidate> due = IntStream.rangeClosed(1, 6).mapToObj(i -> due(i, 0.5 + i * 0.01)).toList();
        List<Long> plan = SessionPlanner.plan(pools(due, List.of(fresh(100), fresh(101))), new Settings(1000, 3, 12, 5));
        int first = plan.indexOf(100L);
        int second = plan.indexOf(101L);
        assertThat(first).isEqualTo(2);
        assertThat(second).isEqualTo(5);
    }

    @Test
    void newCardsNeverExceedTheAllowance() {
        List<Candidate> news = IntStream.rangeClosed(1, 20).mapToObj(i -> fresh(100 + i)).toList();
        assertThat(SessionPlanner.plan(pools(List.of(), news), new Settings(1000, 3, 12, 4))).hasSize(4);
        assertThat(SessionPlanner.plan(pools(List.of(), news), new Settings(1000, 3, 12, 0))).isEmpty();
    }

    @Test
    void theQuizAlwaysHasItsMinimumEvenIfEachCardIsSlow() {
        List<Candidate> notes = IntStream.rangeClosed(1, 10).mapToObj(i -> of(i, CardState.REVIEW, EntryType.IMAGE, ExerciseLevel.CHECKBOX, 0.8)).toList();
        assertThat(SessionPlanner.plan(pools(notes, List.of()), new Settings(10, 3, 12, 5))).hasSize(3);
    }

    @Test
    void spareTimeGoesToWeakSpotsThenToCardsAboutToBeDue() {
        Pools pools = Pools.of(List.of(due(1, 0.85)), List.of(), List.of(due(2, 0.92), due(3, 0.80)), List.of(due(4, 0.95)));
        List<Long> plan = SessionPlanner.plan(pools, new Settings(1000, 1, 12, 5));
        assertThat(plan).containsExactly(1L, 3L, 2L, 4L);
    }

    @Test
    void aCardListedInTwoPoolsIsOnlyPlannedOnce() {
        Candidate card = due(1, 0.8);
        Pools pools = Pools.of(List.of(card), List.of(), List.of(card), List.of(card));
        assertThat(SessionPlanner.plan(pools, QUIZ)).containsExactly(1L);
    }

    @Test
    void anEmptyCollectionGivesAnEmptyPlan() {
        assertThat(SessionPlanner.plan(pools(List.of(), List.of()), QUIZ)).isEmpty();
    }

    @Test
    void theHardCapWinsOverTheMinimum() {
        List<Candidate> many = IntStream.rangeClosed(1, 10).mapToObj(i -> due(i, 0.8)).toList();
        assertThat(SessionPlanner.plan(pools(many, List.of()), new Settings(1000, 8, 2, 5))).hasSize(2);
    }

    // ---- new cards are never starved, and cards you just failed are spaced out ---------------------------------------------

    private static Candidate failedRecently(long id) {
        return of(id, CardState.RELEARNING, EntryType.CARD, ExerciseLevel.CHECKBOX, 0.95);
    }

    @Test
    void aHeapOfDueCardsCannotPushEveryNewCardOut() {
        List<Candidate> due = IntStream.rangeClosed(1, 30).mapToObj(i -> due(i, 0.85)).toList();
        List<Candidate> news = IntStream.rangeClosed(1, 6).mapToObj(i -> fresh(100 + i)).toList();
        List<Long> plan = SessionPlanner.plan(pools(due, news), new Settings(90, 3, 12, 5, 3, 1.0));
        assertThat(plan).as("as many as the time allows").hasSizeBetween(10, 12);
        assertThat(plan.stream().filter(id -> id > 100)).as("the reserved new cards").hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    void withoutReservedPlacesDueCardsStillTakeEverything() {
        List<Candidate> due = IntStream.rangeClosed(1, 30).mapToObj(i -> due(i, 0.85)).toList();
        List<Long> plan = SessionPlanner.plan(pools(due, List.of(fresh(101), fresh(102), fresh(103))), QUIZ);
        assertThat(plan.stream().filter(id -> id > 100)).isEmpty();
    }

    @Test
    void reservedPlacesAreOnlyUsedWhenThereAreNewCardsAndNeverExceedTheAllowance() {
        List<Candidate> due = IntStream.rangeClosed(1, 30).mapToObj(i -> due(i, 0.85)).toList();
        assertThat(SessionPlanner.plan(pools(due, List.of()), new Settings(90, 3, 12, 5, 3, 1.0))).hasSize(12).allMatch(id -> id <= 30);
        List<Candidate> news = IntStream.rangeClosed(1, 6).mapToObj(i -> fresh(100 + i)).toList();
        assertThat(SessionPlanner.plan(pools(due, news), new Settings(90, 3, 12, 2, 3, 1.0)).stream().filter(id -> id > 100)).hasSize(2);
    }

    @Test
    void cardsYouJustFailedCannotTakeOverTheQuiz() {
        List<Candidate> failed = IntStream.rangeClosed(1, 10).mapToObj(i -> failedRecently(i)).toList();
        List<Candidate> ordinary = IntStream.rangeClosed(11, 20).mapToObj(i -> due(i, 0.85)).toList();
        List<Candidate> due = new java.util.ArrayList<>(failed);
        due.addAll(ordinary);
        List<Long> plan = SessionPlanner.plan(pools(due, List.of()), new Settings(1000, 3, 12, 5, 0, 0.35));
        assertThat(plan).hasSize(12);
        assertThat(plan.stream().filter(id -> id <= 10)).as("failed cards: at most a third").hasSizeLessThanOrEqualTo(5);
    }

    @Test
    void whenThereIsNothingElseTheFailedOnesComeBackToFillTheMinimum() {
        List<Candidate> failed = IntStream.rangeClosed(1, 10).mapToObj(i -> failedRecently(i)).toList();
        assertThat(SessionPlanner.plan(pools(failed, List.of()), new Settings(1000, 3, 12, 5, 0, 0.1))).hasSize(3);
    }

    @Test
    void theCardsThatWaitedAreTheOnesYouSeeNextTime() {
        List<Candidate> failed = IntStream.rangeClosed(1, 12).mapToObj(i -> failedRecently(i)).toList();
        Settings settings = new Settings(1000, 3, 12, 0, 0, 0.35);
        java.util.Set<Long> seen = new java.util.HashSet<>();
        java.util.Random random = new java.util.Random(5);
        for (int quiz = 0; quiz < 12; quiz++) {
            seen.addAll(SessionPlanner.plan(pools(failed, List.of()), settings, random));
        }
        assertThat(seen).as("over a few quizzes every failed card gets its turn, not always the same ones").hasSizeGreaterThan(8);
    }

    @Test
    void withARandomSourceEquallyUrgentCardsTakeTurnsAndTheSameSeedGivesTheSamePlan() {
        List<Candidate> due = IntStream.rangeClosed(1, 40).mapToObj(i -> due(i, 0.85)).toList();
        Settings settings = new Settings(1000, 3, 12, 5, 0, 1.0);
        java.util.Set<List<Long>> plans = new java.util.HashSet<>();
        for (long seed = 0; seed < 20; seed++) {
            plans.add(SessionPlanner.plan(pools(due, List.of()), settings, new java.util.Random(seed)));
        }
        assertThat(plans.size()).isGreaterThan(10);
        assertThat(SessionPlanner.plan(pools(due, List.of()), settings, new java.util.Random(3)))
                .isEqualTo(SessionPlanner.plan(pools(due, List.of()), settings, new java.util.Random(3)));
        assertThat(SessionPlanner.plan(pools(due, List.of()), settings)).as("without randomness it is deterministic").isEqualTo(SessionPlanner.plan(pools(due, List.of()), settings));
    }
}
