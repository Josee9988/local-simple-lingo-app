package com.simplelingo.review;

import com.simplelingo.entry.Entry;
import com.simplelingo.review.domain.CardSchedule;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.Direction;
import com.simplelingo.review.domain.ExerciseLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** Persistent form of a {@link CardSchedule}. All the logic lives in the pure domain classes. */
@Entity
@Table(name = "review_state")
public class ReviewState {

    @Id
    @Column(name = "entry_id")
    private Long entryId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "entry_id")
    private Entry entry;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CardState state;

    private Double stability;
    private Double difficulty;

    @Column(nullable = false)
    private int lapses;

    @Column(nullable = false)
    private int streak;

    @Column(name = "last_reviewed_at")
    private Instant lastReviewedAt;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "next_direction", nullable = false)
    private Direction nextDirection;

    @Enumerated(EnumType.STRING)
    @Column(name = "exercise_level", nullable = false)
    private ExerciseLevel level;

    @Column(nullable = false)
    private int reviews;

    @Column(nullable = false)
    private int failures;

    @Column(nullable = false)
    private boolean suspended;

    /** Paused because its pack (or all the starter material) is hidden, not one by one: showing the pack again resumes only these. */
    @Column(name = "hidden_with_pack", nullable = false)
    private boolean hiddenWithPack;

    protected ReviewState() {
    }

    public ReviewState(Entry entry, CardSchedule schedule) {
        this.entry = entry;
        apply(schedule);
    }

    public CardSchedule toSchedule() {
        return new CardSchedule(state, stability, difficulty, lapses, streak, lastReviewedAt, dueAt, nextDirection, level);
    }

    public void apply(CardSchedule schedule) {
        this.state = schedule.state();
        this.stability = schedule.stability();
        this.difficulty = schedule.difficulty();
        this.lapses = schedule.lapses();
        this.streak = schedule.streak();
        this.lastReviewedAt = schedule.lastReviewedAt();
        this.dueAt = schedule.dueAt();
        this.nextDirection = schedule.nextDirection();
        this.level = schedule.level();
    }

    /** Updates the schedule and the totals after a review. */
    public void applyReview(CardSchedule schedule, boolean success) {
        apply(schedule);
        reviews++;
        if (!success) {
            failures++;
        }
    }

    /** Back to a never-studied entry. The review history stays in the log. */
    public void reset(CardSchedule fresh) {
        apply(fresh);
        reviews = 0;
        failures = 0;
    }

    /** Pausing or resuming this entry in particular: from then on what happens to its pack does not change it. */
    public void setSuspended(boolean suspended) {
        this.suspended = suspended;
        this.hiddenWithPack = false;
    }

    public int getReviews() {
        return reviews;
    }

    public int getFailures() {
        return failures;
    }

    public boolean isSuspended() {
        return suspended;
    }

    public Long getEntryId() {
        return entryId;
    }

    public Entry getEntry() {
        return entry;
    }

    public CardState getState() {
        return state;
    }

    public Double getStability() {
        return stability;
    }

    public Double getDifficulty() {
        return difficulty;
    }

    public int getLapses() {
        return lapses;
    }

    public int getStreak() {
        return streak;
    }

    public Instant getLastReviewedAt() {
        return lastReviewedAt;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Direction getNextDirection() {
        return nextDirection;
    }

    public ExerciseLevel getLevel() {
        return level;
    }
}
