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
@Table(name = "sync_deletion", uniqueConstraints = {
        @UniqueConstraint(name = "uk_sync_deletion", columnNames = {"user_id", "item_type", "client_id"})
})
public class SyncDeletion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "item_type", nullable = false, length = 16)
    private String itemType;

    @Column(name = "client_id", nullable = false, length = 64)
    private String clientId;

    protected SyncDeletion() {}

    public SyncDeletion(User user, String itemType, String clientId) {
        this.user = user;
        this.itemType = itemType;
        this.clientId = clientId;
    }

    public String getItemType() { return itemType; }
    public String getClientId() { return clientId; }
}
