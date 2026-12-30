package com.simplelingo.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Study settings, bound from {@code simplelingo.*} in application.properties. */
@ConfigurationProperties("simplelingo")
public record SimpleLingoProperties(
        @DefaultValue Session session,
        @DefaultValue Scheduler scheduler,
        @DefaultValue Seo seo,
        @DefaultValue Dictionary dictionary) {

    /**
     * @param index whether search engines may index the pages. Off by default: this is a private study tool,
     *              so pages are served with {@code noindex}. Turn it on only for a public demo.
     */
    public record Seo(@DefaultValue("false") boolean index) {
    }

    /**
     * Translation suggestions while typing come from free bilingual dictionaries (FreeDict), downloaded once per pair
     * of languages and kept on this machine.
     *
     * @param dir        where the dictionaries are kept; blank means {@code ~/.simplelingo/dictionaries}
     * @param download   whether a dictionary that is not on disk yet may be downloaded (set it to false to stay fully offline)
     * @param catalogUrl the FreeDict catalogue that says where each dictionary is
     */
    public record Dictionary(@DefaultValue("") String dir, @DefaultValue("true") boolean download,
                             @DefaultValue("https://freedict.org/freedict-database.json") String catalogUrl) {
    }

    /**
     * @param budgetSeconds   time the daily quiz aims for
     * @param minCards        the quiz never has fewer cards than this (when they exist), however slow
     * @param maxCards        ...nor more than this
     * @param practiceSize    cards per batch when you keep practising, and in "practise what I fail"
     * @param newCardsPerDay  new cards the daily quiz introduces
     * @param minNewCards     of those, how many keep their place even when many cards are due, so new material never stops arriving
     * @param learningShare   largest share of a quiz that cards you just failed may take: the rest come back in later quizzes
     */
    public record Session(
            @DefaultValue("90") int budgetSeconds,
            @DefaultValue("3") int minCards,
            @DefaultValue("12") int maxCards,
            @DefaultValue("10") int practiceSize,
            @DefaultValue("5") int newCardsPerDay,
            @DefaultValue("3") int minNewCards,
            @DefaultValue("0.35") double learningShare) {
    }

    public record Scheduler(
            @DefaultValue("0.90") double desiredRetention,
            @DefaultValue("365") int maxIntervalDays,
            @DefaultValue("10m") Duration learningStep,
            @DefaultValue("7") double typingMinStabilityDays,
            @DefaultValue("2") int typingMinStreak,
            @DefaultValue("8") int leechLapses) {
    }
}
