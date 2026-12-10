package com.example.studybudybackend.backend.repository;

import com.example.studybudybackend.backend.domain.StudyTimer;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyTimerRepository extends JpaRepository<StudyTimer, Long> {
    List<StudyTimer> findByUser_Id(Long userId);
    Optional<StudyTimer> findByUser_IdAndClientId(Long userId, String clientId);
    void deleteByUser_IdAndEndsAtLessThanEqual(Long userId, Instant now);
}
