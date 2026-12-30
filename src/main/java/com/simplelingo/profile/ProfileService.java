package com.simplelingo.profile;

import com.simplelingo.common.LocalizedException;
import com.simplelingo.entry.EntryRepository;
import com.simplelingo.i18n.UiBundles;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The learner: the language they speak, the languages they study and how well. */
@Service
public class ProfileService {

    public record LanguageView(String code, Level level, long entries,
                               @io.swagger.v3.oas.annotations.media.Schema(description = "Entries that keep the language in use: yours, and starter entries you have reviewed. "
                                       + "While there are none, the language can be changed or removed.") long fixed) {
    }

    public record ProfileView(String baseLanguage, String uiLanguage, boolean onboarded, boolean starterMaterial,
                              List<LanguageView> languages, List<String> supportedUi,
                              @io.swagger.v3.oas.annotations.media.Schema(description = "Reviews a day you aim for") int dailyGoal,
                              @io.swagger.v3.oas.annotations.media.Schema(description = "How likely you want to remember a card when it comes back, 0.70 to 0.97") double desiredRetention) {
    }

    /** What a fresh installation starts with; the welcome page then offers the browser's own language. */
    static final String DEFAULT_BASE_LANGUAGE = "es";

    private final ProfileRepository profiles;
    private final StudyLanguageRepository languages;
    private final EntryRepository entries;
    private final UiBundles bundles;
    private final Clock clock;
    private final jakarta.persistence.EntityManager entityManager;
    private final ApplicationEventPublisher events;

    public ProfileService(ProfileRepository profiles, StudyLanguageRepository languages, EntryRepository entries,
                          UiBundles bundles, Clock clock, jakarta.persistence.EntityManager entityManager, ApplicationEventPublisher events) {
        this.entityManager = entityManager;
        this.events = events;
        this.profiles = profiles;
        this.languages = languages;
        this.entries = entries;
        this.bundles = bundles;
        this.clock = clock;
    }

    private Profile profile() {
        return profiles.findById((short) 1).orElseThrow(() -> new IllegalStateException("The profile row is created by migration V5"));
    }

    @Transactional(readOnly = true)
    public String baseLanguage() {
        return profile().getBaseLanguage();
    }

    @Transactional(readOnly = true)
    public ProfileView view() {
        Profile profile = profile();
        return new ProfileView(profile.getBaseLanguage(), bundles.resolve(profile.getBaseLanguage()), profile.isOnboarded(), profile.isStarterMaterial(),
                languageViews(), List.copyOf(bundles.supported()), profile.getDailyGoal(), profile.getDesiredRetention());
    }

    @Transactional
    public ProfileView update(String baseLanguage, Boolean onboarded, Boolean starterMaterial) {
        return update(baseLanguage, onboarded, starterMaterial, null, null);
    }

    @Transactional
    public ProfileView update(String baseLanguage, Boolean onboarded, Boolean starterMaterial, Integer dailyGoal, Double desiredRetention) {
        Profile profile = profile();
        if (dailyGoal != null) {
            if (dailyGoal < 1 || dailyGoal > 500) {
                throw new LocalizedException("error.dailyGoal");
            }
            profile.setDailyGoal(dailyGoal);
        }
        if (desiredRetention != null) {
            if (!(desiredRetention >= 0.70 && desiredRetention <= 0.97)) { // (written this way it also refuses NaN)
                throw new LocalizedException("error.retention");
            }
            profile.setDesiredRetention(desiredRetention);
            events.publishEvent(new ProfileEvents.RetentionChanged(desiredRetention));
        }
        boolean baseChanged = false;
        if (baseLanguage != null) {
            String code = LanguageCatalog.normalize(baseLanguage);
            if (code == null) {
                throw new LocalizedException("error.unknownLanguage", baseLanguage);
            }
            baseChanged = !code.equals(profile.getBaseLanguage());
            profile.setBaseLanguage(code);
        }
        if (onboarded != null) {
            profile.setOnboarded(onboarded);
        }
        if (starterMaterial != null && starterMaterial != profile.isStarterMaterial()) {
            profile.setStarterMaterial(starterMaterial);
            events.publishEvent(new ProfileEvents.StarterMaterialChanged(starterMaterial));
        } else if (baseChanged) {
            events.publishEvent(new ProfileEvents.LearningChanged());
        }
        return view();
    }

    /**
     * Deletes everything the learner has stored (entries, pictures, schedules, history, the languages they study)
     * and returns the profile to how it was on the first run, so the welcome steps start again.
     * Reviews, pictures and schedules go with their entries (the database cascades).
     */
    @Transactional
    public ProfileView eraseEverything() {
        entries.deleteAllInBatch();
        languages.deleteAllInBatch();
        // bulk deletes bypass the persistence context: forget what it still holds about rows that no longer exist
        entityManager.clear(); // (pending changes were already written when the bulk deletes ran)
        Profile profile = profile();
        profile.setBaseLanguage(DEFAULT_BASE_LANGUAGE);
        profile.setOnboarded(false);
        profile.setStarterMaterial(true);
        profile.setDailyGoal(Profile.DEFAULT_DAILY_GOAL);
        profile.setDesiredRetention(Profile.DEFAULT_RETENTION);
        events.publishEvent(new ProfileEvents.RetentionChanged(Profile.DEFAULT_RETENTION));
        entityManager.createNativeQuery("DELETE FROM earned_persona").executeUpdate();
        events.publishEvent(new ProfileEvents.Erased());
        return view();
    }

    @Transactional(readOnly = true)
    public double desiredRetention() {
        return profile().getDesiredRetention();
    }

    @Transactional(readOnly = true)
    public int dailyGoal() {
        return profile().getDailyGoal();
    }

    @Transactional(readOnly = true)
    public boolean starterMaterial() {
        return profile().isStarterMaterial();
    }

    @Transactional(readOnly = true)
    public List<LanguageView> languageViews() {
        return languages.findAllByOrderByPositionAscCodeAsc().stream()
                .map(l -> new LanguageView(l.getCode(), l.getLevel(), entries.countByLanguage(l.getCode()), entries.countFixedByLanguage(l.getCode())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<Level> levelOf(String code) {
        return languages.findById(code).map(StudyLanguage::getLevel);
    }

    /** Adds a language to study, or just updates its level when it is already there. */
    @Transactional
    public LanguageView add(String code, Level level) {
        String normalized = requireKnown(code);
        StudyLanguage existing = languages.findById(normalized).orElse(null);
        if (existing != null) {
            existing.setLevel(level);
        } else {
            int next = languages.findAll().stream().mapToInt(StudyLanguage::getPosition).max().orElse(0) + 1;
            languages.save(new StudyLanguage(normalized, level, next, clock.instant()));
        }
        events.publishEvent(new ProfileEvents.LearningChanged());
        return new LanguageView(normalized, level, entries.countByLanguage(normalized), entries.countFixedByLanguage(normalized));
    }

    @Transactional
    public LanguageView setLevel(String code, Level level) {
        StudyLanguage language = languages.findById(requireKnown(code))
                .orElseThrow(() -> new LocalizedException(404, "error.languageNotFound", code));
        language.setLevel(level);
        events.publishEvent(new ProfileEvents.LearningChanged());
        return new LanguageView(language.getCode(), level, entries.countByLanguage(language.getCode()), entries.countFixedByLanguage(language.getCode()));
    }

    /**
     * Removes a language from the list. Your own entries are never deleted as a side effect: a language still in use stays.
     * Starter material you never studied does not count as use (it goes with the language), so a language you just added
     * can be swapped for another one.
     */
    @Transactional
    public void remove(String code) {
        String normalized = requireKnown(code);
        long inUse = entries.countFixedByLanguage(normalized);
        if (inUse > 0) {
            throw new LocalizedException(409, "error.languageInUse", normalized, inUse); // nothing has been touched yet
        }
        events.publishEvent(new ProfileEvents.LanguageLeaving(normalized)); // only unstudied starter material is left: it goes too
        languages.deleteById(normalized);
    }

    /**
     * The language an entry belongs to: the requested one (registered on the spot if it is a valid language the
     * learner has not listed yet) or, when none is given, the first language they study.
     */
    @Transactional
    public String resolveLanguage(String requested) {
        if (requested == null || requested.isBlank()) {
            return languages.findAllByOrderByPositionAscCodeAsc().stream().findFirst().map(StudyLanguage::getCode)
                    .orElseThrow(() -> new LocalizedException("error.noStudyLanguage"));
        }
        String code = requireKnown(requested);
        if (!languages.existsById(code)) {
            add(code, null);
        }
        return code;
    }

    private static String requireKnown(String code) {
        String normalized = LanguageCatalog.normalize(code);
        if (normalized == null) {
            throw new LocalizedException("error.unknownLanguage", code);
        }
        return normalized;
    }
}
