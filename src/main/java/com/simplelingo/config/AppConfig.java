package com.simplelingo.config;

import com.simplelingo.review.domain.ReviewScheduler;
import com.simplelingo.review.domain.SchedulerSettings;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
class AppConfig {

    /** Overridable in tests to freeze or move time. */
    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }

    @Bean
    ReviewScheduler reviewScheduler(SimpleLingoProperties properties, Clock clock) {
        SimpleLingoProperties.Scheduler s = properties.scheduler();
        return new ReviewScheduler(
                new SchedulerSettings(
                        s.desiredRetention(),
                        s.maxIntervalDays(),
                        s.learningStep(),
                        s.typingMinStabilityDays(),
                        s.typingMinStreak()),
                clock.getZone());
    }
}
