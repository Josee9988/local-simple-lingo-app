package com.simplelingo.packs;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A starter pack that was installed once: it is not installed again by itself, even if its entries are deleted. */
@Entity
@Table(name = "installed_pack")
public class InstalledPack {

    @Id
    @Column(name = "pack_id")
    private String packId;

    @Column(name = "installed_at", nullable = false)
    private Instant installedAt;

    /** false: the learner hid this pack, so its entries are paused and it is not added again. */
    @Column(nullable = false)
    private boolean visible = true;

    protected InstalledPack() {
    }

    InstalledPack(String packId, Instant installedAt) {
        this.packId = packId;
        this.installedAt = installedAt;
    }

    public String getPackId() {
        return packId;
    }

    public boolean isVisible() {
        return visible;
    }

    void setVisible(boolean visible) {
        this.visible = visible;
    }
}
