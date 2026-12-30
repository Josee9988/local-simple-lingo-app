package com.simplelingo.review.domain;

/**
 * FSRS memory model of one card.
 *
 * @param stability  days for the recall probability to drop from 100% to 90%
 * @param difficulty intrinsic difficulty, from 1 (easy) to 10 (hard)
 */
public record MemoryState(double stability, double difficulty) {
}
