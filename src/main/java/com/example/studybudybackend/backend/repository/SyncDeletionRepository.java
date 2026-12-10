package com.example.studybudybackend.backend.repository;

import com.example.studybudybackend.backend.domain.SyncDeletion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SyncDeletionRepository extends JpaRepository<SyncDeletion, Long> {
    List<SyncDeletion> findByUser_Id(Long userId);
    boolean existsByUser_IdAndItemTypeAndClientId(Long userId, String itemType, String clientId);
}
