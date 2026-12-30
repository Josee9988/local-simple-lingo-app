package com.simplelingo.packs;

import com.simplelingo.common.LocalizedException;
import com.simplelingo.entry.Entry;
import com.simplelingo.entry.EntryRepository;
import com.simplelingo.entry.EntryService;
import com.simplelingo.entry.TextPair;
import com.simplelingo.profile.Level;
import com.simplelingo.profile.ProfileEvents;
import com.simplelingo.profile.ProfileService;
import com.simplelingo.review.ReviewStateRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Starter material: ready-made entries for the language and level the learner says they have, so that even someone who
 * writes few notes never runs out of things to study. It is on by default (the packs of each studied language and level
 * are added by themselves) and can be hidden: hiding pauses those entries, it never deletes anything.
 *
 * <p>Only the learner's <em>current</em> level is offered. When they move up, the next level's packs are added and the
 * earlier ones simply stop being offered: whatever was already added stays in the list and keeps being reviewed.
 * Entries from packs are always studied after the learner's own, so the learner's notes come first.
 *
 * <p>Packs are JSON files in {@code resources/packs/}, one per language, level and theme. Each entry carries its
 * translation into every base language the author could cover, and a pack is only used for a learner whose base
 * language it covers.
 */
@Service
public class PackService {

    private static final Logger log = LoggerFactory.getLogger(PackService.class);

    /** A word or sentence, or (when {@code image} is set) a picture whose {@code front} is its title and {@code back} what it says. */
    record PackEntry(String front, Map<String, String> back, String image) {
    }

    record PackFile(String id, String language, Level level, Map<String, String> title, String about, List<PackEntry> entries) {
    }

    @Schema(description = "A starter pack for this learner's language and level")
    public record PackInfo(String id, String language, Level level, String title, int entries, int alreadyAdded, List<String> examples,
                           @Schema(description = "false when you hid this pack: its entries are paused and it is not added again") boolean visible) {
    }

    @Schema(description = "Starter entries that belong to other levels than yours")
    public record OtherLevels(@Schema(description = "Not used yet: these are the ones that can be removed") int removable,
                              @Schema(description = "Already reviewed, rewritten or labelled: these stay") int kept) {
    }

    @Schema(description = "What a clean-up removed")
    public record Cleanup(int removed, int kept) {
    }

    /** How many words of a pack the list shows, so the learner can see what is inside before adding it. */
    private static final int EXAMPLES = 4;

    /** Without a level the learner is treated as a beginner: that is where material is least likely to overwhelm. */
    private static final Level DEFAULT_LEVEL = Level.A1;

    private final List<PackFile> packs = new ArrayList<>();
    /** Picture of a pack -> how it is recognised in the list (the pictures themselves are only read when they are added). */
    private final Map<String, String> imageKeys = new java.util.concurrent.ConcurrentHashMap<>();
    private final ProfileService profile;
    private final EntryService entryService;
    private final EntryRepository entries;
    private final InstalledPackRepository installed;
    private final ReviewStateRepository states;
    private final Clock clock;
    private final boolean autoInstall;

    public PackService(JsonMapper mapper, ProfileService profile, EntryService entryService, EntryRepository entries,
                       InstalledPackRepository installed, ReviewStateRepository states, Clock clock,
                       @Value("${simplelingo.packs.auto-install:true}") boolean autoInstall) throws IOException {
        this.profile = profile;
        this.entryService = entryService;
        this.entries = entries;
        this.installed = installed;
        this.states = states;
        this.clock = clock;
        this.autoInstall = autoInstall;
        for (Resource resource : new PathMatchingResourcePatternResolver().getResources("classpath*:packs/*.json")) {
            try (InputStream in = resource.getInputStream()) {
                packs.add(mapper.readValue(in, PackFile.class));
            }
        }
        packs.sort(Comparator.comparing(PackFile::id));
    }

    private static Level effective(Level level) {
        return level == null ? DEFAULT_LEVEL : level;
    }

    /** The packs that suit this learner now: for each language they study, those of their current level in their own language. */
    @Transactional(readOnly = true)
    public List<PackInfo> available() {
        if (!profile.starterMaterial()) {
            return List.of();
        }
        String base = profile.baseLanguage();
        String uiLanguage = profile.view().uiLanguage();
        List<PackInfo> offered = new ArrayList<>();
        Map<String, Boolean> visibility = new java.util.HashMap<>();
        installed.findAll().forEach(row -> visibility.put(row.getPackId(), row.isVisible()));
        for (PackFile pack : suitable(base)) {
            List<PackEntry> content = content(pack, base);
            offered.add(new PackInfo(pack.id(), pack.language(), pack.level(),
                    pack.title().getOrDefault(uiLanguage, pack.title().get("en")), content.size(), alreadyAdded(pack, base),
                    content.stream().limit(EXAMPLES).map(PackEntry::front).toList(), visibility.getOrDefault(pack.id(), true)));
        }
        return offered;
    }

    private List<PackFile> suitable(String base) {
        List<PackFile> found = new ArrayList<>();
        for (var language : profile.languageViews()) {
            Level level = effective(language.level());
            for (PackFile pack : packs) {
                if (pack.language().equals(language.code()) && pack.level() == level && !content(pack, base).isEmpty()) {
                    found.add(pack);
                }
            }
        }
        return found;
    }

    @Transactional
    public EntryService.BulkResult install(String id) {
        PackInfo info = available().stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new LocalizedException(404, "error.packNotAvailable", id));
        if (!info.visible()) { // adding a hidden pack by hand shows it again
            installed.findById(id).ifPresent(row -> row.setVisible(true));
            states.showPack(id);
        }
        return installPack(find(id).orElseThrow(), info.language());
    }

    /**
     * Hides or shows one pack. Hiding pauses its entries (nothing is deleted) and stops it being added again, even if it was
     * never installed; showing resumes them and adds whatever is missing.
     */
    @Transactional
    public PackInfo setVisible(String id, boolean visible) {
        PackInfo info = available().stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new LocalizedException(404, "error.packNotAvailable", id));
        InstalledPack row = installed.findById(id).orElse(null);
        if (row == null) {
            row = installed.save(new InstalledPack(id, clock.instant()));
        }
        row.setVisible(visible);
        if (!visible) {
            states.hidePack(id);
        } else {
            states.showPack(id);
            installPack(find(id).orElseThrow(), info.language());
        }
        return available().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    private EntryService.BulkResult installPack(PackFile pack, String language) {
        String base = profile.baseLanguage();
        // what this pack already brought stays as it is, even if it was translated into another language back then
        Set<String> present = entries.findFrontsOfPack(pack.id());
        List<TextPair> missing = pairs(pack, base).stream().filter(p -> !present.contains(p.front())).toList();
        EntryService.BulkResult texts = entryService.createAll(missing, language, pack.id());
        int created = texts.created();
        int duplicates = pairs(pack, base).size() - created;
        for (PackEntry picture : pack.entries()) {
            if (picture.image() == null || picture.back() == null || picture.back().get(base) == null) {
                continue;
            }
            // looked up first instead of caught afterwards: an exception would have doomed the whole transaction
            if (entries.existsByLanguageAndDedupKey(language, imageKey(picture.image()))) {
                duplicates++;
            } else {
                entryService.createImage(language, picture.front(), picture.back().get(base), upload(picture.image()), pack.id());
                created++;
            }
        }
        EntryService.BulkResult result = new EntryService.BulkResult(created, duplicates);
        if (!installed.existsById(pack.id())) {
            installed.save(new InstalledPack(pack.id(), clock.instant()));
        }
        return result;
    }

    /**
     * Adds, once, every pack that suits the learner now and has not been installed before. Entries the learner deletes are
     * not added again, and nothing happens while the starter material is hidden.
     */
    @Transactional
    public int sync() {
        if (!autoInstall || !profile.starterMaterial()) {
            return 0;
        }
        int added = 0;
        for (PackFile pack : suitable(profile.baseLanguage())) {
            if (!installed.existsById(pack.id())) {
                added += installPack(pack, pack.language()).created();
            }
        }
        return added;
    }

    /** Packs in the list whose level is not the learner's current level in that language. */
    private Map<String, int[]> outsideCurrentLevel() {
        Map<String, Level> levels = new java.util.HashMap<>();
        profile.languageViews().forEach(l -> levels.put(l.code(), effective(l.level())));
        Map<String, int[]> outside = new java.util.LinkedHashMap<>();
        for (Object[] row : entries.countStarterByPack()) {
            String id = (String) row[0];
            PackFile pack = find(id).orElse(null);
            if (pack == null || levels.get(pack.language()) != pack.level()) {
                outside.put(id, new int[] {((Number) row[1]).intValue(), ((Number) row[2]).intValue()});
            }
        }
        return outside;
    }

    /** How much starter material from other levels is in the list, and how much of it can go (what was never studied). */
    @Transactional(readOnly = true)
    public OtherLevels otherLevels() {
        int total = 0;
        int studied = 0;
        for (int[] counts : outsideCurrentLevel().values()) {
            total += counts[0];
            studied += counts[1];
        }
        return new OtherLevels(total - studied, studied);
    }

    /**
     * Removes the starter entries that belong to other levels and have never been used. What was reviewed, rewritten or labelled
     * stays, and so does everything the learner wrote. The removed packs are forgotten, so they come back on their own if the
     * learner returns to that level; the ones they hid stay hidden.
     */
    @Transactional
    public Cleanup removeOtherLevels() {
        Map<String, int[]> outside = outsideCurrentLevel();
        int removed = 0;
        int kept = 0;
        for (var pack : outside.entrySet()) {
            removed += entries.deleteUnstudiedFromPack(pack.getKey());
            kept += pack.getValue()[1];
        }
        installed.deleteAll(installed.findAllById(outside.keySet()).stream().filter(InstalledPack::isVisible).toList());
        installed.flush();
        return new Cleanup(removed, kept);
    }

    @EventListener
    @Transactional
    void onLearningChanged(ProfileEvents.LearningChanged event) {
        sync();
    }

    @EventListener
    @Transactional
    void onStarterMaterialChanged(ProfileEvents.StarterMaterialChanged event) {
        if (event.enabled()) {
            List<String> hidden = installed.findByVisibleFalse().stream().map(InstalledPack::getPackId).toList();
            states.showStarterMaterialExcept(hidden.isEmpty() ? List.of("") : hidden); // the packs you hid stay hidden
            sync();
        } else {
            states.hideStarterMaterial();
        }
    }

    @EventListener
    @Transactional
    void onLanguageLeaving(ProfileEvents.LanguageLeaving event) {
        entries.deleteUnstudiedStarterByLanguage(event.code());
        installed.deleteAllByIdInBatch(packs.stream().filter(p -> p.language().equals(event.code())).map(PackFile::id).toList());
    }

    @EventListener
    @Transactional
    void onErased(ProfileEvents.Erased event) {
        installed.deleteAllInBatch();
    }

    /** An installation that already exists gets the material for its learner's level as soon as it starts. */
    @EventListener(ApplicationReadyEvent.class)
    void onStart() {
        try {
            int added = sync();
            if (added > 0) {
                log.info("Added {} starter entries for the learner's current level", added);
            }
        } catch (RuntimeException e) {
            log.warn("Could not add the starter material: {}", e.toString());
        }
    }

    private Optional<PackFile> find(String id) {
        return packs.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    /** What a pack holds for this learner: every entry that has a translation into their language. */
    private static List<PackEntry> content(PackFile pack, String base) {
        return pack.entries().stream().filter(e -> e.back() != null && e.back().get(base) != null).toList();
    }

    private static List<TextPair> pairs(PackFile pack, String base) {
        return content(pack, base).stream().filter(e -> e.image() == null).map(e -> new TextPair(e.front(), e.back().get(base))).toList();
    }

    /** A picture of a pack with its small preview, from the application's own resources. */
    private static EntryService.ImageUpload upload(String path) {
        String thumb = path.replaceFirst("\\.(png|jpe?g|webp)$", ".thumb.$1");
        return new EntryService.ImageUpload(read("packs/" + path), resource("packs/" + thumb) ? read("packs/" + thumb) : null);
    }

    private String imageKey(String path) {
        return imageKeys.computeIfAbsent(path, p -> EntryService.imageKey(read("packs/" + p)));
    }

    private static boolean resource(String path) {
        return new org.springframework.core.io.ClassPathResource(path).exists();
    }

    private static byte[] read(String path) {
        try (InputStream in = new org.springframework.core.io.ClassPathResource(path).getInputStream()) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException("Missing starter picture " + path, e);
        }
    }

    private int alreadyAdded(PackFile pack, String base) {
        Set<String> present = entries.findFrontsOfPack(pack.id());
        List<String> keys = new ArrayList<>();
        int added = 0;
        for (PackEntry entry : content(pack, base)) {
            if (entry.image() == null && present.contains(entry.front())) {
                added++; // perhaps translated into another language
            } else {
                keys.add(entry.image() == null ? Entry.dedupKey(entry.front(), entry.back().get(base)) : imageKey(entry.image()));
            }
        }
        return added + entries.findExistingKeys(pack.language(), keys).size();
    }
}
