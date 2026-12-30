package com.simplelingo.entry;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The picture of an {@code IMAGE} entry. A separate entity so listing entries never loads picture bytes. */
@Entity
@Table(name = "entry_image")
public class EntryImage {

    @Id
    @Column(name = "entry_id")
    private Long entryId;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(nullable = false)
    private byte[] data;

    @Column(name = "thumb_type")
    private String thumbType;

    private byte[] thumbnail;

    @Column(name = "size_bytes", nullable = false)
    private int sizeBytes;

    @Column(nullable = false, length = 64)
    private String sha256;

    protected EntryImage() {
    }

    public EntryImage(Long entryId, String contentType, byte[] data, String thumbType, byte[] thumbnail, String sha256) {
        this.entryId = entryId;
        this.contentType = contentType;
        this.data = data;
        this.thumbType = thumbType;
        this.thumbnail = thumbnail;
        this.sizeBytes = data.length;
        this.sha256 = sha256;
    }

    public Long getEntryId() {
        return entryId;
    }

    public String getContentType() {
        return contentType;
    }

    public byte[] getData() {
        return data;
    }

    public String getThumbType() {
        return thumbType;
    }

    public byte[] getThumbnail() {
        return thumbnail;
    }

    public int getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }
}
