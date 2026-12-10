package com.example.studybudybackend.backend.controller;

import com.example.studybudybackend.backend.domain.StudyTimer;
import com.example.studybudybackend.backend.domain.SyncDeletion;
import com.example.studybudybackend.backend.domain.User;
import com.example.studybudybackend.backend.domain.UserTodo;
import com.example.studybudybackend.backend.repository.StudyTimerRepository;
import com.example.studybudybackend.backend.repository.SyncDeletionRepository;
import com.example.studybudybackend.backend.repository.UserRepository;
import com.example.studybudybackend.backend.repository.UserTodoRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Account scoped synchronization for active timers and todos. */
@RestController
@RequestMapping("/api/sync")
public class SyncController {
    private static final Pattern CLIENT_ID = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");
    private static final int MAX_TIMERS = 200;
    private static final int MAX_TODOS = 500;

    private final UserRepository users;
    private final StudyTimerRepository timers;
    private final UserTodoRepository todos;
    private final SyncDeletionRepository deletions;

    public SyncController(UserRepository users, StudyTimerRepository timers,
                          UserTodoRepository todos, SyncDeletionRepository deletions) {
        this.users = users;
        this.timers = timers;
        this.todos = todos;
        this.deletions = deletions;
    }

    @GetMapping
    @Transactional
    public SyncState read(@AuthenticationPrincipal Object principal) {
        User user = currentUser(principal);
        timers.deleteByUser_IdAndEndsAtLessThanEqual(user.getId(), Instant.now());
        return state(user.getId());
    }

    @PostMapping
    @Transactional
    public SyncState sync(@AuthenticationPrincipal Object principal,
                          @RequestBody SyncRequest request) {
        User user = currentUser(principal);
        Long userId = user.getId();
        Instant now = Instant.now();

        for (String id : safe(request.deletedTimerIds())) {
            if (!validId(id)) continue;
            saveDeletion(user, "timer", id);
            timers.findByUser_IdAndClientId(userId, id).ifPresent(timers::delete);
        }
        for (String id : safe(request.deletedTodoIds())) {
            if (!validId(id)) continue;
            saveDeletion(user, "todo", id);
            todos.findByUser_IdAndClientId(userId, id).ifPresent(todos::delete);
        }

        Set<String> deletedTimerIds = deletedIds(userId, "timer");
        for (TimerDto dto : safe(request.timers()).stream().limit(MAX_TIMERS).toList()) {
            if (!validTimer(dto) || dto.endsAt() <= now.toEpochMilli()
                    || deletedTimerIds.contains(dto.id())) continue;
            timers.findByUser_IdAndClientId(userId, dto.id()).orElseGet(() -> timers.save(
                    new StudyTimer(user, dto.id(), clean(dto.goal(), 200), dto.durationSeconds(),
                            Instant.ofEpochMilli(dto.endsAt()))));
        }

        Set<String> deletedTodoIds = deletedIds(userId, "todo");
        for (TodoDto dto : safe(request.todos()).stream().limit(MAX_TODOS).toList()) {
            if (!validTodo(dto) || deletedTodoIds.contains(dto.id())) continue;
            todos.findByUser_IdAndClientId(userId, dto.id()).orElseGet(() -> todos.save(
                    new UserTodo(user, dto.id(), clean(dto.title(), 200), clean(dto.tag(), 100))));
        }
        timers.deleteByUser_IdAndEndsAtLessThanEqual(userId, now);
        return state(userId);
    }

    private User currentUser(Object principal) {
        if (principal instanceof Jwt jwt) {
            try {
                long userId = Long.parseLong(jwt.getSubject());
                if (userId <= 0) throw new NumberFormatException();
                return users.findById(userId)
                        .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                                HttpStatus.UNAUTHORIZED, "Signed-in account was not found."));
            } catch (NumberFormatException exception) {
                throw new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "The token subject must identify a local user.");
            }
        }

        if (principal instanceof OAuth2User oauthUser) {
            String email = oauthUser.getAttribute("email");
            if (email != null && !email.isBlank()) {
                return users.findByEmailIgnoreCase(email)
                        .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                                HttpStatus.UNAUTHORIZED, "Signed-in account was not found."));
            }
        }

        throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }

    private void saveDeletion(User user, String type, String id) {
        if (!deletions.existsByUser_IdAndItemTypeAndClientId(user.getId(), type, id)) {
            deletions.save(new SyncDeletion(user, type, id));
        }
    }

    private Set<String> deletedIds(Long userId, String type) {
        return deletions.findByUser_Id(userId).stream()
                .filter(item -> item.getItemType().equals(type))
                .map(SyncDeletion::getClientId).collect(java.util.stream.Collectors.toSet());
    }

    private SyncState state(Long userId) {
        List<TimerDto> activeTimers = timers.findByUser_Id(userId).stream()
                .filter(timer -> timer.getEndsAt().isAfter(Instant.now()))
                .map(timer -> new TimerDto(timer.getClientId(), timer.getGoal(),
                        timer.getDurationSeconds(), timer.getEndsAt().toEpochMilli()))
                .toList();
        List<TodoDto> storedTodos = todos.findByUser_IdOrderByIdAsc(userId).stream()
                .map(todo -> new TodoDto(todo.getClientId(), todo.getTitle(), todo.getTag()))
                .toList();
        List<SyncDeletion> allDeletions = deletions.findByUser_Id(userId);
        return new SyncState(activeTimers, storedTodos,
                allDeletions.stream().filter(d -> d.getItemType().equals("timer"))
                        .map(SyncDeletion::getClientId).toList(),
                allDeletions.stream().filter(d -> d.getItemType().equals("todo"))
                        .map(SyncDeletion::getClientId).toList());
    }

    private static boolean validId(String id) {
        return id != null && CLIENT_ID.matcher(id).matches();
    }

    private static boolean validTimer(TimerDto dto) {
        return dto != null && validId(dto.id()) && dto.goal() != null
                && dto.durationSeconds() != null && dto.durationSeconds() > 0
                && dto.durationSeconds() <= 86_400 && dto.endsAt() != null
                && dto.endsAt() > 0 && dto.endsAt() < 4_102_444_800_000L;
    }

    private static boolean validTodo(TodoDto dto) {
        return dto != null && validId(dto.id()) && dto.title() != null
                && !dto.title().isBlank();
    }

    private static String clean(String value, int limit) {
        String trimmed = value == null ? "" : value.trim();
        return trimmed.length() <= limit ? trimmed : trimmed.substring(0, limit);
    }

    private static <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    public record TimerDto(String id, String goal, Integer durationSeconds, Long endsAt) {}
    public record TodoDto(String id, String title, String tag) {}
    public record SyncRequest(List<TimerDto> timers, List<TodoDto> todos,
                              List<String> deletedTimerIds, List<String> deletedTodoIds) {}
    public record SyncState(List<TimerDto> timers, List<TodoDto> todos,
                            List<String> deletedTimerIds, List<String> deletedTodoIds) {}
}
