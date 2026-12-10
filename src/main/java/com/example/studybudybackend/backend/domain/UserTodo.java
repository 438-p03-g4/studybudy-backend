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

@Entity
@Table(name = "user_todo", uniqueConstraints = {
        @UniqueConstraint(name = "uk_todo_user_client", columnNames = {"user_id", "client_id"})
})
public class UserTodo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "client_id", nullable = false, length = 64)
    private String clientId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 100)
    private String tag;

    protected UserTodo() {}

    public UserTodo(User user, String clientId, String title, String tag) {
        this.user = user;
        this.clientId = clientId;
        this.title = title;
        this.tag = tag;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getClientId() { return clientId; }
    public String getTitle() { return title; }
    public String getTag() { return tag; }
}
