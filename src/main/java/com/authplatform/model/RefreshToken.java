package com.authplatform.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String token;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column
    private Instant revokedAt;

    // Set only by rotation, so logout and theft revocations never qualify for the reuse grace window.
    @Column
    private Instant rotatedAt;

    // Optimistic lock guard: two concurrent refreshes of the same token cannot both rotate it;
    // the loser fails with an optimistic-lock exception (mapped to 409) instead of both succeeding.
    @Version
    @Column(nullable = false)
    private Long version;

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    public RefreshToken() {}

    public RefreshToken(String token, Long userId, Instant expiresAt) {
        this.token = token;
        this.userId = userId;
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }

    public Instant getCreatedAt() { return createdAt; }

    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }

    public Instant getRotatedAt() { return rotatedAt; }

    public void markRotated(Instant at) {
        this.revokedAt = at;
        this.rotatedAt = at;
    }

    public boolean wasRotatedWithin(long windowMs) {
        return rotatedAt != null && Instant.now().isBefore(rotatedAt.plusMillis(windowMs));
    }

    /** Optimistic-lock version, managed by Hibernate. Exposed for observability/testing; no setter. */
    public Long getVersion() { return version; }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }
}
