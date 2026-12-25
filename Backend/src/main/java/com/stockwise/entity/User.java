package com.stockwise.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(
        name = "app_users",
        uniqueConstraints = @UniqueConstraint(name = "uk_app_users_email", columnNames = "email")
)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private UserRole role;

    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "date_display_format", nullable = false, length = 16)
    private DateDisplayFormat dateDisplayFormat = DateDisplayFormat.DD_MM_YYYY;

    @Column(name = "dashboard_show_health_cards", nullable = false)
    private boolean dashboardShowHealthCards = true;

    @Column(name = "dashboard_show_health_distribution", nullable = false)
    private boolean dashboardShowHealthDistribution = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected User() {
    }

    public User(String fullName, String email, String passwordHash, UserRole role) {
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    @PrePersist
    void setCreatedAt() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public void setRole(UserRole role) {
        this.role = role;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }

    public void invalidateTokens() {
        tokenVersion = Math.addExact(tokenVersion, 1);
    }

    public DateDisplayFormat getDateDisplayFormat() {
        return dateDisplayFormat;
    }

    public boolean isDashboardShowHealthCards() {
        return dashboardShowHealthCards;
    }

    public boolean isDashboardShowHealthDistribution() {
        return dashboardShowHealthDistribution;
    }

    public void updatePreferences(
            DateDisplayFormat dateDisplayFormat,
            boolean dashboardShowHealthCards,
            boolean dashboardShowHealthDistribution
    ) {
        this.dateDisplayFormat = dateDisplayFormat;
        this.dashboardShowHealthCards = dashboardShowHealthCards;
        this.dashboardShowHealthDistribution = dashboardShowHealthDistribution;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
