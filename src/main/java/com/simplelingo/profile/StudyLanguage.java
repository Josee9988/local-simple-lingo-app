package com.simplelingo.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A language being studied, with the learner's own estimate of their level. */
@Entity
@Table(name = "study_language")
public class StudyLanguage {

    @Id
    private String code;

    @Enumerated(EnumType.STRING)
    private Level level;

    @Column(nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StudyLanguage() {
    }

    public StudyLanguage(String code, Level level, int position, Instant createdAt) {
        this.code = code;
        this.level = level;
        this.position = position;
        this.createdAt = createdAt;
    }

    public String getCode() {
        return code;
    }

    public Level getLevel() {
        return level;
    }

    public void setLevel(Level level) {
        this.level = level;
    }

    public int getPosition() {
        return position;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
