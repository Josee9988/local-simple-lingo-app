package com.simplelingo.profile;

/** What happened to the learner's profile, for the parts of the app that react to it (such as the starter material). */
public final class ProfileEvents {

    private ProfileEvents() {
    }

    /** A language was added, its level changed, or the base language changed: what suits the learner may be different now. */
    public record LearningChanged() {
    }

    /** The learner turned the starter material on or off. */
    public record StarterMaterialChanged(boolean enabled) {
    }

    /** A language is about to leave the list: whatever was only starter material for it, and never studied, goes too. */
    public record LanguageLeaving(String code) {
    }

    /** The learner chose how likely they want to be to remember a card when it comes back. */
    public record RetentionChanged(double retention) {
    }

    /** The learner asked for everything to be erased, and nothing has been touched yet. */
    public record AboutToErase() {
    }

    /** Everything was erased and the profile is back to its first-run state. */
    public record Erased() {
    }
}
