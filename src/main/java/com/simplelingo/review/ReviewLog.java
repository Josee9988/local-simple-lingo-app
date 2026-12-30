package com.simplelingo.review;

import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.Direction;
import com.simplelingo.review.domain.ExerciseLevel;
import com.simplelingo.review.domain.Result;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Append-only record of one review. */
@Entity
@Table(name = "review_log")
public class ReviewLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @Column(name = "reviewed_at", nullable = false)
    private Instant reviewedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Direction direction;

    @Enumerated(EnumType.STRING)
    @Column(name = "exercise_level", nullable = false)
    private ExerciseLevel exerciseLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Result result;

    @Column(name = "typed_answer")
    private String typedAnswer;

    @Enumerated(EnumType.STRING)
    @Column(name = "state_before", nullable = false)
    private CardState stateBefore;

    @Enumerated(EnumType.STRING)
    @Column(name = "state_after", nullable = false)
    private CardState stateAfter;

    @Column(name = "stability_after", nullable = false)
    private double stabilityAfter;

    @Column(name = "client_ref")
    private UUID clientRef;

    /** How long the answer took, when the browser said; null for reviews recorded before this was kept. */
    @Column(name = "duration_ms")
    private Integer durationMs;

    protected ReviewLog() {
    }

    public ReviewLog(Long entryId, Instant reviewedAt, Direction direction, ExerciseLevel exerciseLevel,
                     Result result, String typedAnswer, CardState stateBefore, CardState stateAfter,
                     double stabilityAfter, UUID clientRef, Integer durationMs) {
        this.durationMs = durationMs;
        this.clientRef = clientRef;
        this.entryId = entryId;
        this.reviewedAt = reviewedAt;
        this.direction = direction;
        this.exerciseLevel = exerciseLevel;
        this.result = result;
        this.typedAnswer = typedAnswer;
        this.stateBefore = stateBefore;
        this.stateAfter = stateAfter;
        this.stabilityAfter = stabilityAfter;
    }

    public Integer getDurationMs() {
        return durationMs;
    }

    public UUID getClientRef() {
        return clientRef;
    }

    public Long getId() {
        return id;
    }

    public Long getEntryId() {
        return entryId;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Direction getDirection() {
        return direction;
    }

    public ExerciseLevel getExerciseLevel() {
        return exerciseLevel;
    }

    public Result getResult() {
        return result;
    }

    public String getTypedAnswer() {
        return typedAnswer;
    }

    public CardState getStateBefore() {
        return stateBefore;
    }

    public CardState getStateAfter() {
        return stateAfter;
    }

    public double getStabilityAfter() {
        return stabilityAfter;
    }
}
