package com.simplelingo.review;

import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.Result;
import java.time.Instant;

/** What the statistics need of a review: reading only this keeps them quick with years of history. */
public record ReviewRow(Instant reviewedAt, Result result, CardState stateBefore, Integer durationMs) {
}
