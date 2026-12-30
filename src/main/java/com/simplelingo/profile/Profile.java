package com.simplelingo.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The single learner of this installation. */
@Entity
@Table(name = "profile")
public class Profile {

    public static final int DEFAULT_DAILY_GOAL = 10;
    public static final double DEFAULT_RETENTION = 0.90;

    @Id
    private Short id = 1;

    @Column(name = "base_language", nullable = false)
    private String baseLanguage;

    @Column(nullable = false)
    private boolean onboarded;

    @Column(name = "starter_material", nullable = false)
    private boolean starterMaterial = true;

    @Column(name = "daily_goal", nullable = false)
    private int dailyGoal = DEFAULT_DAILY_GOAL;

    @Column(name = "desired_retention", nullable = false)
    private double desiredRetention = DEFAULT_RETENTION;

    protected Profile() {
    }

    public String getBaseLanguage() {
        return baseLanguage;
    }

    public void setBaseLanguage(String baseLanguage) {
        this.baseLanguage = baseLanguage;
    }

    public boolean isOnboarded() {
        return onboarded;
    }

    public void setOnboarded(boolean onboarded) {
        this.onboarded = onboarded;
    }

    public boolean isStarterMaterial() {
        return starterMaterial;
    }

    public void setStarterMaterial(boolean starterMaterial) {
        this.starterMaterial = starterMaterial;
    }

    public int getDailyGoal() {
        return dailyGoal;
    }

    public void setDailyGoal(int dailyGoal) {
        this.dailyGoal = dailyGoal;
    }

    public double getDesiredRetention() {
        return desiredRetention;
    }

    public void setDesiredRetention(double desiredRetention) {
        this.desiredRetention = desiredRetention;
    }
}
