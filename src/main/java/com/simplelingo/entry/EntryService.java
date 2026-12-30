package com.simplelingo.entry;

import com.simplelingo.common.text.TextNormalizer;
import com.simplelingo.common.LocalizedException;
import com.simplelingo.config.SimpleLingoProperties;
import com.simplelingo.entry.domain.EntryType;
import com.simplelingo.entry.domain.ImageFormats;
import com.simplelingo.profile.LanguageCatalog;
import com.simplelingo.profile.ProfileService;
import com.simplelingo.review.ReviewState;
import com.simplelingo.review.ReviewStateRepository;
import com.simplelingo.review.domain.CardSchedule;
import com.simplelingo.review.domain.CardState;
import com.simplelingo.review.domain.ReviewScheduler;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EntryService {

    public static final int MAX_LENGTH = 2000;
    /** FSRS difficulty from which an entry counts as hard. */
    public static final double HARD_DIFFICULTY = 7.0;
    /** Spacing between neighbouring positions, so moving one entry rarely renumbers the others. */
    private static final long GAP = 1024;

    /** Result of a bulk creation. */
    public record BulkResult(int created, int duplicates) {
    }

    private final EntryRepository entries;
    private final ReviewStateRepository states;
    private final Clock clock;
    private final ReviewScheduler scheduler;
    private final SimpleLingoProperties properties;
    private final EntryImageRepository images;
    private final ProfileService profile;

    public EntryService(EntryRepository entries, EntryImageRepository images, ReviewStateRepository states, Clock clock,
                        ReviewScheduler scheduler, SimpleLingoProperties properties, ProfileService profile) {
        this.profile = profile;
        this.images = images;
        this.entries = entries;
        this.states = states;
        this.clock = clock;
        this.scheduler = scheduler;
        this.properties = properties;
    }

    /** A picture as uploaded: the browser sends a downscaled JPEG plus a small thumbnail. */
    public record ImageUpload(byte[] data, byte[] thumbnail) {
    }

    /** Largest picture accepted. The browser downsizes before uploading, so real ones are far smaller. */
    public static final int MAX_IMAGE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_THUMBNAIL_BYTES = 512 * 1024;

    static void requireImageSize(long bytes) {
        if (bytes > MAX_IMAGE_BYTES) {
            throw new LocalizedException("error.imageTooLarge", MAX_IMAGE_BYTES / (1024 * 1024));
        }
    }

    /** Counts for the quick-filter chips. */
    public record Facets(int all, int cards, int notes, int images, int due, int newEntries, int learning, int graduated,
                         int failed, int hard, int leeches, int suspended, int own, int starter) {
    }

    @Transactional(readOnly = true)
    public List<EntryView> list() {
        return search(EntryQuery.all());
    }

    @Transactional(readOnly = true)
    public List<EntryView> search(EntryQuery query) {
        Instant now = clock.instant();
        String needle = TextNormalizer.normalize(query.text());
        return states.findAllWithEntry().stream()
                .filter(s -> query.language() == null || s.getEntry().getLanguage().equals(query.language()))
                .filter(s -> query.type() == null || s.getEntry().getType() == query.type())
                .filter(s -> needle.isEmpty() || matchesText(s.getEntry(), needle))
                .filter(s -> query.tag() == null || s.getEntry().getTags().contains(query.tag()))
                .filter(s -> matches(s, query.filter(), now))
                .map(s -> view(s, now))
                .sorted(comparator(query.sort()))
                .toList();
    }

    /** A label and how many entries carry it. */
    public record TagCount(String tag, int entries) {
    }

    /** Every label in use, the most used first. */
    @Transactional(readOnly = true)
    public List<TagCount> tags(String language) {
        java.util.Map<String, Integer> counts = new java.util.TreeMap<>();
        for (String tags : entries.allTags(language == null || language.isBlank() ? null : language)) {
            for (String tag : tags.split(",")) {
                counts.merge(tag, 1, Integer::sum);
            }
        }
        return counts.entrySet().stream().map(e -> new TagCount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingInt(TagCount::entries).reversed().thenComparing(TagCount::tag)).toList();
    }

    /** The entries a session about one label must leave out. */
    @Transactional(readOnly = true)
    public List<Long> idsWithoutTag(String tag) {
        return entries.idsWithoutTag(tag.strip().toLowerCase(java.util.Locale.ROOT));
    }

    @Transactional(readOnly = true)
    public Facets facets(String language) {
        Instant now = clock.instant();
        List<ReviewState> all = states.findAllWithEntry().stream()
                .filter(s -> language == null || s.getEntry().getLanguage().equals(language)).toList();
        int cards = (int) all.stream().filter(s -> s.getEntry().getType() == EntryType.CARD).count();
        int images = (int) all.stream().filter(s -> s.getEntry().getType() == EntryType.IMAGE).count();
        return new Facets(all.size(), cards, all.size() - cards - images, images,
                count(all, EntryFilter.DUE, now), count(all, EntryFilter.NEW, now), count(all, EntryFilter.LEARNING, now),
                count(all, EntryFilter.REVIEW, now), count(all, EntryFilter.FAILED, now), count(all, EntryFilter.HARD, now),
                count(all, EntryFilter.LEECH, now), count(all, EntryFilter.SUSPENDED, now),
                count(all, EntryFilter.OWN, now), count(all, EntryFilter.STARTER, now));
    }

    /** How many entries there are, and how far along: the few numbers the home page shows. */
    public record Progress(long all, long newEntries, long learning, long graduated) {
    }

    @Transactional(readOnly = true)
    public Progress progress(String language) {
        long fresh = 0;
        long learning = 0;
        long graduated = 0;
        for (Object[] row : states.countByState(language)) {
            long count = (Long) row[1];
            switch ((CardState) row[0]) {
                case NEW -> fresh += count;
                case LEARNING, RELEARNING -> learning += count;
                case REVIEW -> graduated += count;
            }
        }
        return new Progress(fresh + learning + graduated, fresh, learning, graduated);
    }

    private int count(List<ReviewState> all, EntryFilter filter, Instant now) {
        return (int) all.stream().filter(s -> matches(s, filter, now)).count();
    }

    private static boolean matchesText(Entry entry, String needle) {
        return TextNormalizer.normalize(entry.getFront()).contains(needle)
                || TextNormalizer.normalize(entry.getBack()).contains(needle);
    }

    private boolean matches(ReviewState s, EntryFilter filter, Instant now) {
        return switch (filter) {
            case ALL -> true;
            case DUE -> !s.isSuspended() && s.getState() != CardState.NEW && !s.getDueAt().isAfter(now);
            case NEW -> s.getState() == CardState.NEW;
            case LEARNING -> s.getState().isShortTerm();
            case REVIEW -> s.getState() == CardState.REVIEW;
            case FAILED -> s.getFailures() > 0;
            case HARD -> s.getDifficulty() != null && s.getDifficulty() >= HARD_DIFFICULTY;
            case LEECH -> isLeech(s);
            case SUSPENDED -> s.isSuspended();
            case OWN -> s.getEntry().getPackId() == null;
            case STARTER -> s.getEntry().getPackId() != null;
        };
    }

    private boolean isLeech(ReviewState s) {
        return s.getLapses() >= properties.scheduler().leechLapses();
    }

    private EntryView view(ReviewState s, Instant now) {
        Double recall = s.getState() == CardState.NEW ? null : scheduler.retrievability(s.toSchedule(), now);
        return EntryView.of(s, recall, isLeech(s));
    }

    private static Comparator<EntryView> comparator(EntrySort sort) {
        return switch (sort) {
            // The repository already returns the list in manual order; the sort is stable.
            case MANUAL -> (a, b) -> 0;
            case NEWEST -> Comparator.comparing(EntryView::createdAt).reversed().thenComparing(EntryView::id, Comparator.reverseOrder());
            case OLDEST -> Comparator.comparing(EntryView::createdAt).thenComparing(EntryView::id);
            case ALPHABETICAL -> Comparator.comparing(e -> TextNormalizer.normalize(e.front()));
            case FAILED -> Comparator.comparingInt(EntryView::failures).reversed()
                    .thenComparing(Comparator.comparingDouble(EntryService::failureRate).reversed());
            case HARD -> Comparator.comparing(EntryView::difficulty, Comparator.nullsLast(Comparator.reverseOrder()));
            case RECALL -> Comparator.comparing(EntryView::recall, Comparator.nullsLast(Comparator.naturalOrder()));
            case DUE -> Comparator.comparing(EntryView::dueAt);
        };
    }

    private static double failureRate(EntryView e) {
        return e.reviews() == 0 ? 0 : (double) e.failures() / e.reviews();
    }

    @Transactional
    public EntryView create(String front, String back, String language) {
        String code = profile.resolveLanguage(language);
        TextPair pair = clean(front, back);
        if (entries.existsByLanguageAndDedupKey(code, Entry.dedupKey(pair.front(), pair.back()))) {
            throw new DuplicateEntryException(pair.front(), pair.back());
        }
        return view(persist(code, pair, clock.instant(), entries.minPosition() - GAP), clock.instant());
    }

    /**
     * Creates every pair that is not already stored (or repeated within the batch). New entries go to
     * the top of the list, keeping the order they had in the input.
     */
    @Transactional
    public BulkResult createAll(List<TextPair> pairs, String language) {
        return createAll(pairs, language, null);
    }

    /** Like {@link #createAll(List, String)}, remembering the starter pack the entries come from ({@code null}: none). */
    @Transactional
    public BulkResult createAll(List<TextPair> pairs, String language, String packId) {
        String code = profile.resolveLanguage(language);
        Instant now = clock.instant();
        // each row can name its own language; the rest go to the one chosen
        java.util.Map<String, List<TextPair>> byLanguage = new java.util.LinkedHashMap<>();
        List<TextPair> cleaned = new ArrayList<>(pairs.size());
        for (TextPair raw : pairs) {
            TextPair text = clean(raw.front(), raw.back());
            String own = LanguageCatalog.normalize(raw.language());
            TextPair pair = new TextPair(text.front(), text.back(), own == null || own.equals(code) ? code : profile.resolveLanguage(own), raw.tags());
            cleaned.add(pair);
            byLanguage.computeIfAbsent(pair.language(), l -> new ArrayList<>()).add(pair);
        }
        java.util.Map<String, Set<String>> seen = new java.util.HashMap<>();
        byLanguage.forEach((l, rows) -> seen.put(l, entries.findExistingKeys(l, rows.stream().map(p -> Entry.dedupKey(p.front(), p.back())).toList())));
        List<TextPair> fresh = cleaned.stream().filter(p -> seen.get(p.language()).add(Entry.dedupKey(p.front(), p.back()))).toList();
        long first = entries.minPosition() - GAP * fresh.size();
        for (int i = 0; i < fresh.size(); i++) {
            TextPair pair = fresh.get(i);
            Entry entry = persist(pair.language(), pair, now, first + GAP * i).getEntry();
            entry.setPackId(packId);
            if (pair.tags() != null && !pair.tags().isBlank()) {
                entry.setTags(pair.tags(), now);
            }
        }
        return new BulkResult(fresh.size(), pairs.size() - fresh.size());
    }

    /**
     * Moves an entry in the manual ordering so that it sits right before {@code beforeId}
     * ({@code null}: at the end of the list).
     */
    @Transactional
    public void move(long id, Long beforeId) {
        Entry entry = entries.findById(id).orElseThrow(() -> new EntryNotFoundException(id));
        if (beforeId != null && beforeId == id) {
            return;
        }
        if (beforeId == null) {
            entry.setPosition(entries.maxPositionExcluding(id) + GAP);
            return;
        }
        Entry before = entries.findById(beforeId).orElseThrow(() -> new EntryNotFoundException(beforeId));
        Long previous = entries.maxPositionBelow(before.getPosition(), id);
        if (previous == null) {
            entry.setPosition(before.getPosition() - GAP);
        } else if (before.getPosition() - previous >= 2) {
            entry.setPosition(previous + (before.getPosition() - previous) / 2);
        } else {
            renumber(entry, before);
        }
    }

    /** No room left between two neighbours: spread everything out again. */
    private void renumber(Entry moved, Entry before) {
        List<Entry> ordered = new ArrayList<>(entries.findAll(Sort.by("position", "id")));
        ordered.removeIf(e -> e.getId().equals(moved.getId()));
        int at = 0;
        while (at < ordered.size() && !ordered.get(at).getId().equals(before.getId())) {
            at++;
        }
        ordered.add(at, moved);
        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).setPosition((i + 1) * GAP);
        }
    }

    /**
     * Creates a photo entry. {@code title} is a short caption (optional) and {@code notes} what the picture says
     * or means (optional): both are revealed or shown around the picture when it is studied.
     */
    @Transactional
    public EntryView createImage(String language, String title, String notes, ImageUpload upload) {
        return createImage(language, title, notes, upload, null);
    }

    /** Like {@link #createImage(String, String, String, ImageUpload)}, remembering the starter pack the picture comes from. */
    @Transactional
    public EntryView createImage(String language, String title, String notes, ImageUpload upload, String packId) {
        String code = profile.resolveLanguage(language);
        String type = ImageFormats.detect(upload.data());
        if (type == null) {
            throw new LocalizedException("error.notAnImage");
        }
        requireImageSize(upload.data().length);
        String thumbType = null;
        byte[] thumbnail = upload.thumbnail() != null && upload.thumbnail().length > 0 ? upload.thumbnail() : null;
        if (thumbnail != null) {
            thumbType = ImageFormats.detect(thumbnail);
            if (thumbType == null || thumbnail.length > MAX_THUMBNAIL_BYTES) {
                thumbnail = null;
                thumbType = null; // a bad preview is not worth failing the upload for: the full image is used instead
            }
        }
        TextPair texts = cleanCaption(title, notes);
        String caption = texts.front();
        String text = texts.back();

        String sha = sha256(upload.data());
        if (entries.existsByLanguageAndDedupKey(code, Entry.IMAGE_KEY + sha)) {
            throw DuplicateEntryException.image();
        }
        Instant now = clock.instant();
        Entry entry = Entry.image(code, caption, text, sha, now);
        entry.setPackId(packId);
        entry.setPosition(entries.minPosition() - GAP);
        entries.save(entry);
        images.save(new EntryImage(entry.getId(), type, upload.data(), thumbType, thumbnail, sha));
        ReviewState state = states.save(new ReviewState(entry, CardSchedule.fresh(now)));
        return view(state, now);
    }

    @Transactional(readOnly = true)
    public EntryImage image(long entryId) {
        return images.findById(entryId).orElseThrow(() -> new EntryNotFoundException(entryId));
    }

    /** The small preview of a picture; empty when none was stored. */
    @Transactional(readOnly = true)
    public java.util.Optional<EntryImageRepository.Picture> thumbnail(long entryId) {
        return images.findThumbnail(entryId);
    }

    /** The key under which a picture is stored for duplicate detection (the same bytes are never added twice). */
    public static String imageKey(byte[] data) {
        return Entry.IMAGE_KEY + sha256(data);
    }

    private static String sha256(byte[] data) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Partial update. {@code type} may be CARD or NOTE (pins it by hand) or AUTO
     * (back to the length-based classification); {@code null} leaves it alone.
     */
    @Transactional
    public EntryView update(long id, String front, String back, String type, Boolean suspended, String language) {
        return update(id, front, back, type, suspended, language, null);
    }

    @Transactional
    public EntryView update(long id, String front, String back, String type, Boolean suspended, String language, String tags) {
        ReviewState state = states.findForUpdate(id).orElseThrow(() -> new EntryNotFoundException(id));
        Entry entry = state.getEntry();
        Instant now = clock.instant();

        boolean image = entry.getType() == EntryType.IMAGE;
        // where it ends up and what it says, both known before touching anything: together they decide whether it is a duplicate
        String code = language == null || language.isBlank() ? entry.getLanguage() : profile.resolveLanguage(language);
        TextPair pair = null;
        String key = entry.getDedupKey();
        if (front != null || back != null) {
            String newFront = front != null ? front : entry.getFront();
            String newBack = back != null ? back : entry.getBack();
            // A picture's notes may be empty; its caption never is (it falls back to a generic one).
            pair = image ? cleanCaption(newFront, newBack) : clean(newFront, newBack);
            key = image ? key : Entry.dedupKey(pair.front(), pair.back());
        }
        boolean moves = !code.equals(entry.getLanguage());
        if ((moves || !key.equals(entry.getDedupKey())) && entries.existsByLanguageAndDedupKeyAndIdNot(code, key, id)) {
            throw pair == null ? new DuplicateEntryException(entry.getFront(), entry.getBack()) : new DuplicateEntryException(pair.front(), pair.back());
        }
        if (moves) {
            entry.setLanguage(code, now);
        }
        if (pair != null) {
            entry.setTexts(pair.front(), pair.back(), now);
        }
        if (type != null) {
            if (image) {
                throw new LocalizedException("error.imageTypeFixed");
            }
            if (type.equalsIgnoreCase("AUTO")) {
                entry.resetType(now);
            } else {
                entry.overrideType(parseType(type), now);
            }
        }
        if (suspended != null) {
            state.setSuspended(suspended);
        }
        if (tags != null) {
            entry.setTags(tags, now);
        }
        return view(state, now);
    }

    /** Forgets all progress: the entry becomes new again. */
    @Transactional
    public EntryView reset(long id) {
        ReviewState state = states.findForUpdate(id).orElseThrow(() -> new EntryNotFoundException(id));
        Instant now = clock.instant();
        state.reset(CardSchedule.fresh(now));
        return view(state, now);
    }

    @Transactional
    public void delete(long id) {
        if (!entries.existsById(id)) {
            throw new EntryNotFoundException(id);
        }
        // The schedule goes first so the persistence context never holds a state pointing at a removed entry.
        states.findById(id).ifPresent(states::delete);
        images.findById(id).ifPresent(images::delete);
        entries.deleteById(id);
    }

    private ReviewState persist(String language, TextPair pair, Instant now, long position) {
        Entry entry = new Entry(language, pair.front(), pair.back(), now);
        entry.setPosition(position);
        entries.save(entry);
        return states.save(new ReviewState(entry, CardSchedule.fresh(now)));
    }

    private static TextPair clean(String front, String back) {
        String f = front == null ? "" : TextNormalizer.storable(front).strip();
        String b = back == null ? "" : TextNormalizer.storable(back).strip();
        if (f.isEmpty() || b.isEmpty()) {
            throw new LocalizedException("error.bothSidesRequired");
        }
        if (f.length() > MAX_LENGTH || b.length() > MAX_LENGTH) {
            throw new LocalizedException("error.tooLong", MAX_LENGTH);
        }
        return new TextPair(f, b);
    }

    private static TextPair cleanCaption(String caption, String notes) {
        String c = caption == null || caption.isBlank() ? "Imagen" : TextNormalizer.storable(caption).strip();
        String n = notes == null ? "" : TextNormalizer.storable(notes).strip();
        if (c.length() > MAX_LENGTH || n.length() > MAX_LENGTH) {
            throw new LocalizedException("error.tooLong", MAX_LENGTH);
        }
        return new TextPair(c, n);
    }

    private static EntryType parseType(String type) {
        EntryType parsed;
        try {
            parsed = EntryType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new LocalizedException("error.invalidType", type);
        }
        if (parsed == EntryType.IMAGE) {
            throw new LocalizedException("error.imageByUpload");
        }
        return parsed;
    }
}
