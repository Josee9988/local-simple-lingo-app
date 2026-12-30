package com.simplelingo.profile;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyLanguageRepository extends JpaRepository<StudyLanguage, String> {

    List<StudyLanguage> findAllByOrderByPositionAscCodeAsc();
}
