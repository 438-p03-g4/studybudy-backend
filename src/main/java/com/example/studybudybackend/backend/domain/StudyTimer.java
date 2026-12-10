package com.example.studybudybackend.backend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(name = "active_study_timer", uniqueConstraints = {
        @UniqueConstraint(name = "uk_timer_user_client", columnNames = {"user_id", "client_id"})
})
public class StudyTimer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "client_id", nullable = false, length = 64)
    private String clientId;

    @Column(nullable = false, length = 200)
    private String goal;

    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    protected StudyTimer() {}

    public StudyTimer(User user, String clientId, String goal, int durationSeconds, Instant endsAt) {
        this.user = user;
        this.clientId = clientId;
        this.goal = goal;
        this.durationSeconds = durationSeconds;
        this.endsAt = endsAt;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getClientId() { return clientId; }
    public String getGoal() { return goal; }
    public int getDurationSeconds() { return durationSeconds; }
    public Instant getEndsAt() { return endsAt; }
}
