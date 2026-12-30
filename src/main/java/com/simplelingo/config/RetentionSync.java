package com.simplelingo.config;

import com.simplelingo.profile.ProfileEvents;
import com.simplelingo.profile.ProfileService;
import com.simplelingo.review.domain.ReviewScheduler;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Keeps the scheduler aiming at the retention the learner chose: when the application starts and whenever it changes. */
@Component
class RetentionSync {

    private final ReviewScheduler scheduler;
    private final ProfileService profile;

    RetentionSync(ReviewScheduler scheduler, ProfileService profile) {
        this.scheduler = scheduler;
        this.profile = profile;
    }

    @EventListener
    void started(ApplicationReadyEvent event) {
        scheduler.desiredRetention(profile.desiredRetention());
    }

    /** Only once it is really saved: a change that is rejected half-way must not leave the scheduler aiming somewhere else. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void changed(ProfileEvents.RetentionChanged event) {
        scheduler.desiredRetention(event.retention());
    }
}
