package com.simplelingo.entry;

import com.simplelingo.common.text.TextNormalizer;
import com.simplelingo.entry.domain.Cloze;
import com.simplelingo.entry.domain.EntryClassifier;
import com.simplelingo.entry.domain.EntryType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One thing to memorise: free text on the left (front) and its translation on the right (back). */
@Entity
@Table(name = "entry")
public class Entry {

    static final String IMAGE_KEY = "image:";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String language;

    @Column(nullable = false)
    private String front;

    @Column(nullable = false)
    private String back;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EntryType type;

    @Column(name = "type_overridden", nullable = false)
    private boolean typeOverridden;

    @Column(name = "dedup_key", nullable = false)
    private String dedupKey;

    /** Place in the user's manual ordering of the list (ascending, sparse). */
    @Column(nullable = false)
    private long position;

    /** The starter pack this entry came from; null when the learner wrote or imported it. */
    @Column(name = "pack_id")
    private String packId;

    /** Free labels, lower case, separated by commas: {@code viaje,trabajo}. */
    @Column(nullable = false)
    private String tags = "";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Entry() {
    }

    public Entry(String language, String front, String back, Instant now) {
        this.language = language;
        this.createdAt = now;
        setTexts(front, back, now);
    }

    public String getPackId() {
        return packId;
    }

    public void setPackId(String packId) {
        this.packId = packId;
    }

    /** Replaces both texts; the type is recomputed unless it was set by hand. */
    public void setTexts(String front, String back, Instant now) {
        this.front = front;
        this.back = back;
        if (type != EntryType.IMAGE) {
            this.dedupKey = dedupKey(front, back); // an image is identified by its picture, not its caption
        }
        if (!typeOverridden) {
            this.type = EntryClassifier.classify(front, back);
        }
        this.updatedAt = now;
    }

    /** An entry whose substance is a picture: {@code front} is its title, {@code back} optional notes. */
    public static Entry image(String language, String title, String notes, String sha256, Instant now) {
        Entry entry = new Entry(language, title, notes, now);
        entry.type = EntryType.IMAGE;
        entry.typeOverridden = true;
        entry.dedupKey = IMAGE_KEY + sha256;
        return entry;
    }

    /** Moves the entry to another language (same texts). */
    public void setLanguage(String language, Instant now) {
        this.language = language;
        this.updatedAt = now;
    }

    /** Pins the type manually. */
    public void overrideType(EntryType type, Instant now) {
        this.type = type;
        this.typeOverridden = true;
        this.updatedAt = now;
    }

    /** Goes back to the automatic, length-based type. */
    public void resetType(Instant now) {
        this.typeOverridden = false;
        this.type = EntryClassifier.classify(front, back);
        this.updatedAt = now;
    }

    /** Two entries with the same key are the same thing: case, accents and punctuation make no difference, which words are hidden does. */
    public static String dedupKey(String front, String back) {
        String asked = Cloze.is(front) ? Cloze.mapped(front, TextNormalizer::normalize) : comparable(front);
        return asked + "|" + comparable(back);
    }

    /** Something that is only signs ("?", "...") is compared as it is: without them there would be nothing left. */
    private static String comparable(String text) {
        String normalized = TextNormalizer.normalize(text);
        return normalized.isEmpty() && text != null ? text.strip() : normalized;
    }

    /** Changes when the picture does, so that its address can be cached for ever; null for entries without one. */
    public String getImageVersion() {
        return type == EntryType.IMAGE && dedupKey.startsWith(IMAGE_KEY) ? dedupKey.substring(IMAGE_KEY.length(), Math.min(dedupKey.length(), IMAGE_KEY.length() + 12)) : null;
    }

    public Long getId() {
        return id;
    }

    public static final int MAX_TAGS = 12;
    public static final int MAX_TAG_LENGTH = 24;

    /** Tidies what was typed ("Viaje, TRABAJO ;viaje"): lower case, no blanks, no repeats, within limits. */
    public static String cleanTags(String typed) {
        if (typed == null) {
            return "";
        }
        java.util.LinkedHashSet<String> tags = new java.util.LinkedHashSet<>();
        for (String piece : typed.split("[,;\\n]")) {
            String tag = TextNormalizer.storable(piece).toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ").replaceFirst("^[\\s#]+", "").strip();
            if (tag.codePointCount(0, tag.length()) > MAX_TAG_LENGTH) { // by characters as people see them: never half an emoji
                tag = tag.substring(0, tag.offsetByCodePoints(0, MAX_TAG_LENGTH)).strip();
            }
            if (!tag.isEmpty()) {
                tags.add(tag);
            }
            if (tags.size() == MAX_TAGS) {
                break;
            }
        }
        return String.join(",", tags);
    }

    public java.util.List<String> getTags() {
        return tags.isEmpty() ? java.util.List.of() : java.util.List.of(tags.split(","));
    }

    public void setTags(String typed, Instant now) {
        this.tags = cleanTags(typed);
        this.updatedAt = now;
    }

    public String getLanguage() {
        return language;
    }

    public String getFront() {
        return front;
    }

    public String getBack() {
        return back;
    }

    public EntryType getType() {
        return type;
    }

    public boolean isTypeOverridden() {
        return typeOverridden;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public long getPosition() {
        return position;
    }

    public void setPosition(long position) {
        this.position = position;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
