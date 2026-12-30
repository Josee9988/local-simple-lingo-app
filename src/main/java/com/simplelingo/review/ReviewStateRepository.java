package com.simplelingo.review;

import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.review.domain.CardState;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ReviewStateRepository extends JpaRepository<ReviewState, Long> {

    @Query("select s from ReviewState s join fetch s.entry order by s.entry.position asc, s.entryId asc")
    List<ReviewState> findAllWithEntry();

    /**
     * The schedule of one entry, for whoever is about to change it: anybody else who wants to change it waits until this
     * transaction ends, and then reads what it left.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ReviewState s where s.entryId = :entryId")
    Optional<ReviewState> findForUpdate(Long entryId);

    /** Graduated or short-term cards whose time has come. */
    @Query("select s from ReviewState s join fetch s.entry where s.state <> :newState and s.dueAt <= :now and s.suspended = false and (:language is null or s.entry.language = :language)")
    List<ReviewState> findDue(Instant now, CardState newState, String language);

    @Query("select count(s) from ReviewState s where s.state <> :newState and s.dueAt <= :now and s.suspended = false and (:language is null or s.entry.language = :language)")
    long countDue(Instant now, CardState newState, String language);

    /** New cards the learner wrote or imported, in the order they were added. */
    @Query("select s from ReviewState s join fetch s.entry where s.state = :newState and s.suspended = false and s.entry.packId is null and (:language is null or s.entry.language = :language) order by s.entry.createdAt asc, s.entryId asc")
    List<ReviewState> findNewOwn(CardState newState, String language, Pageable pageable);

    /** A random sample of the new starter cards that are not pictures (a fixed order would always show the same first ones). */
    @Query("select s from ReviewState s join fetch s.entry where s.state = :newState and s.suspended = false and s.entry.packId is not null and s.entry.type <> :image and (:language is null or s.entry.language = :language) order by random()")
    List<ReviewState> findNewStarterText(CardState newState, String language, EntryType image, Pageable pageable);

    /** A random sample of the new starter pictures, asked for apart so that thousands of words can never push them out. */
    @Query("select s from ReviewState s join fetch s.entry where s.state = :newState and s.suspended = false and s.entry.packId is not null and s.entry.type = :image and (:language is null or s.entry.language = :language) order by random()")
    List<ReviewState> findNewStarterPictures(CardState newState, String language, EntryType image, Pageable pageable);

    /** When the next graduated or short-term card comes due (null when nothing is scheduled). */
    @Query("select min(s.dueAt) from ReviewState s where s.state <> :newState and s.dueAt > :now and s.suspended = false and (:language is null or s.entry.language = :language)")
    Instant findNextDue(Instant now, CardState newState, String language);

    @Query("select count(s) from ReviewState s where s.state = :newState and s.suspended = false and (:language is null or s.entry.language = :language)")
    long countNew(CardState newState, String language);

    /**
     * Graduated cards that are not due yet but have been troublesome, and were not already
     * reviewed today: candidates to fill a session once everything due is done.
     */
    @Query("""
            select s from ReviewState s join fetch s.entry
            where s.state = :reviewState and s.suspended = false and s.dueAt > :now and s.lastReviewedAt < :startOfToday
              and (s.lapses > 0 or s.difficulty >= :hardDifficulty)
              and (:language is null or s.entry.language = :language)
            """)
    List<ReviewState> findWeak(Instant now, Instant startOfToday, CardState reviewState, double hardDifficulty, String language);

    /** Graduated cards that are not due yet, soonest first: material for "keep practising". */
    @Query("select s from ReviewState s join fetch s.entry where s.state = :reviewState and s.suspended = false and s.dueAt > :now and (:language is null or s.entry.language = :language) order by s.dueAt asc")
    List<ReviewState> findUpcoming(Instant now, CardState reviewState, String language, Pageable pageable);

    /** Everything that has ever been failed, for the "practice what I fail" mode. */
    @Query("select s from ReviewState s join fetch s.entry where s.suspended = false and s.state <> :newState and s.failures > 0 and (:language is null or s.entry.language = :language)")
    List<ReviewState> findFailed(CardState newState, String language);

    @Query("select count(s) from ReviewState s where s.suspended = false and s.state <> :newState and s.failures > 0 and (:language is null or s.entry.language = :language)")
    long countFailed(CardState newState, String language);

    /** How many cards are due on a day, not counting the one being rescheduled. */
    @Query("select count(s) from ReviewState s where s.entryId <> :excludedId and s.suspended = false and s.dueAt >= :from and s.dueAt < :to")
    int countDueBetween(Instant from, Instant to, long excludedId);

    @Query("select s from ReviewState s join fetch s.entry where s.failures > 0 and (:language is null or s.entry.language = :language) order by s.failures desc, s.entryId asc")
    List<ReviewState> findMostFailed(String language, Pageable pageable);

    @Query("select s.dueAt from ReviewState s where s.suspended = false and s.state <> :newState and (:language is null or s.entry.language = :language)")
    List<Instant> findDueDates(CardState newState, String language);

    /** How long each studied card is expected to be remembered (FSRS stability, in days). */
    @Query("select s.stability from ReviewState s where s.stability is not null and s.state <> :newState and s.suspended = false and (:language is null or s.entry.language = :language)")
    List<Double> findStabilities(CardState newState, String language);

    /** Entries per state, in one language (all of them when null): [state, entries]. */
    @Query("select s.state, count(s) from ReviewState s where (:language is null or s.entry.language = :language) group by s.state")
    List<Object[]> countByState(String language);

    /** Pauses every starter entry that is not paused already (the learner's own entries are never touched). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReviewState s set s.suspended = true, s.hiddenWithPack = true where s.suspended = false and s.entryId in (select e.id from Entry e where e.packId is not null)")
    int hideStarterMaterial();

    /** Resumes the starter entries that were paused with their pack, except those of the packs that stay hidden. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReviewState s set s.suspended = false, s.hiddenWithPack = false where s.hiddenWithPack = true and s.entryId in (select e.id from Entry e where e.packId is not null and e.packId not in :hidden)")
    int showStarterMaterialExcept(Collection<String> hidden);

    /** Pauses the entries of one starter pack that are not paused already. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReviewState s set s.suspended = true, s.hiddenWithPack = true where s.suspended = false and s.entryId in (select e.id from Entry e where e.packId = :packId)")
    int hidePack(String packId);

    /** Resumes the entries of one starter pack that were paused with it. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReviewState s set s.suspended = false, s.hiddenWithPack = false where s.hiddenWithPack = true and s.entryId in (select e.id from Entry e where e.packId = :packId)")
    int showPack(String packId);
}
