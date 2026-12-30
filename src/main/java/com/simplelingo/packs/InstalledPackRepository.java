package com.simplelingo.packs;

import org.springframework.data.jpa.repository.JpaRepository;

interface InstalledPackRepository extends JpaRepository<InstalledPack, String> {

    java.util.List<InstalledPack> findByVisibleFalse();
}
