package com.simplelingo.review;

import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.Result;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReviewLogRepository extends JpaRepository<ReviewLog, Long> {

    /** How many cards were seen for the first time since {@code since}. */
    @Query("select count(l) from ReviewLog l where l.stateBefore = :newState and l.reviewedAt >= :since")
    long countIntroducedSince(Instant since, CardState newState);

    /** The latest answers given in a language (all languages when null), newest first: they tell how well the learner is doing. */
    @Query("select l.result from ReviewLog l, com.simplelingo.entry.Entry e where e.id = l.entryId and (:language is null or e.language = :language) order by l.reviewedAt desc, l.id desc")
    java.util.List<Result> recentResults(String language, org.springframework.data.domain.Pageable pageable);

    java.util.Optional<ReviewLog> findByClientRef(java.util.UUID clientRef);

    /** The reviews since a moment, oldest first, in one language (all of them when null). */
    @Query("select new com.simplelingo.review.ReviewRow(l.reviewedAt, l.result, l.stateBefore, l.durationMs) from ReviewLog l, com.simplelingo.entry.Entry e where e.id = l.entryId and l.reviewedAt >= :since and (:language is null or e.language = :language) order by l.reviewedAt asc, l.id asc")
    java.util.List<ReviewRow> findSince(Instant since, String language);

    /** Reviews since a moment in one language (all of them when null). */
    @Query("select count(l) from ReviewLog l, com.simplelingo.entry.Entry e where e.id = l.entryId and l.reviewedAt >= :since and (:language is null or e.language = :language)")
    long countSince(Instant since, String language);

    /** How long the latest answers took, newest first (only those whose time was recorded). */
    @Query("select l.durationMs from ReviewLog l where l.durationMs is not null order by l.reviewedAt desc, l.id desc")
    java.util.List<Integer> recentDurations(org.springframework.data.domain.Pageable pageable);

    /**
     * Every quarter of an hour with a review, ever, counted from 1970. Which day each one belongs to depends on the learner's
     * time zone (every zone is a whole number of quarters away from UTC), so that is left to the caller.
     */
    @Query(value = "select distinct cast(floor(extract(epoch from reviewed_at) / 900) as bigint) from review_log", nativeQuery = true)
    java.util.List<Long> studiedQuarters();

    /** When each entry that has been studied (and not started over since) was seen for the first time. */
    @Query("select min(l.reviewedAt) from ReviewLog l, ReviewState s where s.entryId = l.entryId and s.state <> :newState and (:language is null or s.entry.language = :language) group by l.entryId")
    java.util.List<Instant> firstSeen(CardState newState, String language);

    /** Reviews and remembered answers per kind of entry and language since {@code since}: [type, language, reviews, remembered]. */
    @Query("select e.type, e.language, count(l), sum(case when l.result <> :struggled then 1 else 0 end) from ReviewLog l, com.simplelingo.entry.Entry e where e.id = l.entryId and l.reviewedAt >= :since and (:language is null or e.language = :language) group by e.type, e.language")
    java.util.List<Object[]> countByKindSince(Instant since, Result struggled, String language);
}
