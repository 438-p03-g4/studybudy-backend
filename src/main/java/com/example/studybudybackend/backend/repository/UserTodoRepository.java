package com.example.studybudybackend.backend.repository;

import com.example.studybudybackend.backend.domain.UserTodo;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserTodoRepository extends JpaRepository<UserTodo, Long> {
    List<UserTodo> findByUser_IdOrderByIdAsc(Long userId);
    Optional<UserTodo> findByUser_IdAndClientId(Long userId, String clientId);
}
