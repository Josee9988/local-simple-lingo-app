package com.simplelingo.entry;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EntryImageRepository extends JpaRepository<EntryImage, Long> {

    /** A picture as it is served. */
    record Picture(String sha256, String contentType, byte[] data) {
    }

    /** Only the preview, without reading the whole picture to show a small one; empty when there is none. */
    @Query("select new com.simplelingo.entry.EntryImageRepository$Picture(i.sha256, i.thumbType, i.thumbnail) from EntryImage i where i.entryId = :entryId and i.thumbnail is not null")
    Optional<Picture> findThumbnail(Long entryId);
}
