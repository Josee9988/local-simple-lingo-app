package com.simplelingo.entry;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EntryRepository extends JpaRepository<Entry, Long> {

    long countByLanguage(String language);

    /** Entries without a label: what a session about that label leaves out. */
    @Query("select e.id from Entry e where locate(concat(',', :tag, ','), concat(',', e.tags, ',')) = 0")
    List<Long> idsWithoutTag(String tag);

    @Query("select e.tags from Entry e where e.tags <> '' and (:language is null or e.language = :language)")
    List<String> allTags(String language);

    @Query("select count(e) from Entry e where (:type is null or e.type = :type) and (:language is null or e.language = :language)")
    long countOf(com.simplelingo.entry.domain.EntryType type, String language);

    boolean existsByLanguageAndDedupKey(String language, String dedupKey);

    boolean existsByLanguageAndDedupKeyAndIdNot(String language, String dedupKey, Long id);

    @Query("select coalesce(min(e.position), 0) from Entry e")
    long minPosition();

    @Query("select coalesce(max(e.position), 0) from Entry e where e.id <> :id")
    long maxPositionExcluding(long id);

    /** Highest position strictly below {@code position}, ignoring the entry being moved. */
    @Query("select max(e.position) from Entry e where e.position < :position and e.id <> :id")
    Long maxPositionBelow(long position, long id);

    @Query("select e.dedupKey from Entry e where e.language = :language and e.dedupKey in :keys")
    Set<String> findKeysAmong(String language, Collection<String> keys);

    /** Which of these keys are taken. Asked in groups: a statement takes 65,535 values at most, and a file can have more rows. */
    default Set<String> findExistingKeys(String language, List<String> keys) {
        Set<String> found = new HashSet<>();
        for (int from = 0; from < keys.size(); from += 5000) {
            found.addAll(findKeysAmong(language, keys.subList(from, Math.min(from + 5000, keys.size()))));
        }
        return found;
    }

    /** The texts of a starter pack that are in the list, whatever language they were translated into. */
    @Query("select e.front from Entry e where e.packId = :packId and e.type <> com.simplelingo.entry.domain.EntryType.IMAGE")
    Set<String> findFrontsOfPack(String packId);

    /**
     * A starter entry the learner has made theirs: reviewed (even if it was started over since), rewritten, labelled or given
     * another type. Clean-ups never delete those.
     */
    String USED = "(s.reviews > 0 or e.updatedAt > e.createdAt or exists (select l.id from ReviewLog l where l.entryId = e.id))";

    /** Per starter pack: how many of its entries are in the list and how many of those the learner has used. */
    @Query("select e.packId, count(e), coalesce(sum(case when " + USED + " then 1 else 0 end), 0) from Entry e, ReviewState s "
            + "where s.entryId = e.id and e.packId is not null group by e.packId")
    List<Object[]> countStarterByPack();

    /** Deletes the entries of a pack that were never used (their schedules and pictures go with them). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Entry e where e.packId = :packId and e.id in (select s.entryId from ReviewState s where not " + USED + ")")
    int deleteUnstudiedFromPack(String packId);

    /** Entries that keep a language in use: the learner's own, and starter entries they have already used. */
    @Query("select count(e) from Entry e, ReviewState s where s.entryId = e.id and e.language = :language and (e.packId is null or " + USED + ")")
    long countFixedByLanguage(String language);

    /** Deletes the starter entries of a language that were never used. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Entry e where e.language = :language and e.packId is not null and e.id in (select s.entryId from ReviewState s where not " + USED + ")")
    int deleteUnstudiedStarterByLanguage(String language);
}
