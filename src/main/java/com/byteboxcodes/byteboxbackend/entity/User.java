package com.byteboxcodes.byteboxbackend.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder

public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(unique = true, nullable = false)
    private String username;

    @Column(nullable = false)
    private String name;

    @Column(nullable = true)
    private String password;

    @Column(nullable = false)
    private String role;

    @Column(name = "bio", columnDefinition = "TEXT", length = 150)
    private String bio;

    @Column(name = "avatar_url")
    private String avatarUrl;

    @Column(name = "github_username")
    private String githubUsername;

    @Column(name = "linkedin_username")
    private String linkedinUsername;

    @Column(name = "twitter_username")
    private String twitterUsername;

    @Column(name = "website_url")
    private String websiteUrl;

    @Column(name = "instagram_username")
    private String instagramUsername;

    @Builder.Default
    @Column(name = "points", columnDefinition = "integer default 0")
    private Integer points = 0;

    @Builder.Default
    @Column(name = "level", columnDefinition = "integer default 1")
    private Integer level = 1;

    @Builder.Default
    @Column(name = "level_xp", columnDefinition = "integer default 0")
    private Integer levelXp = 0;

    @Builder.Default
    @Column(name = "current_streak")
    private Integer currentStreak = 0;

    @Builder.Default
    @Column(name = "max_streak")
    private Integer maxStreak = 0;

    @Column(name = "last_accepted_date")
    private LocalDate lastAcceptedDate;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_language")
    private ProgrammingLanguage preferredLanguage = ProgrammingLanguage.CPP;

    @Builder.Default
    @Column(name = "is_premium", nullable = false, columnDefinition = "boolean default false")
    private boolean isPremium = false;

    @Column(name = "active_title")
    private String activeTitle;

    @Column(name = "active_avatar")
    private String activeAvatar;

    @Column(name = "active_card")
    private String activeCard;

    @Builder.Default
    @Column(name = "spent_coins", nullable = false, columnDefinition = "integer default 0")
    private Integer spentCoins = 0;

    @Builder.Default
    @Column(name = "bonus_coins", nullable = false, columnDefinition = "integer default 0")
    private Integer bonusCoins = 0;

    @Builder.Default
    @Column(name = "streak_restores", nullable = false, columnDefinition = "integer default 0")
    private Integer streakRestores = 0;

    @Builder.Default
    @Column(name = "lost_streak", nullable = false, columnDefinition = "integer default 0")
    private Integer lostStreak = 0;

    @Column(name = "lost_streak_date")
    private LocalDate lostStreakDate;

    private LocalDateTime createdAt;

    public Integer getCurrentStreak() {
        return currentStreak == null ? 0 : currentStreak;
    }

    public Integer getEffectiveCurrentStreak() {
        if (currentStreak == null || currentStreak == 0)
            return 0;
        if (lastAcceptedDate == null)
            return 0;

        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        long diff = ChronoUnit.DAYS.between(lastAcceptedDate, today);

        if (diff > 1) {
            return 0;
        }
        return currentStreak;
    }

    public Integer getMaxStreak() {
        return maxStreak == null ? 0 : maxStreak;
    }

    public int getAvailableByteCoins() {
        int earned = (points == null ? 0 : points) + (bonusCoins == null ? 0 : bonusCoins);
        int spent = spentCoins == null ? 0 : spentCoins;
        return Math.max(0, earned - spent);
    }

    public int getStreakRestoreCount() {
        return streakRestores == null ? 0 : Math.max(0, streakRestores);
    }

    public int getRecoverableStreakCount() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        if (currentStreak != null && currentStreak > 0 && lastAcceptedDate != null
                && ChronoUnit.DAYS.between(lastAcceptedDate, today) > 1) {
            return currentStreak;
        }
        return lostStreak != null && lostStreak > 0 ? lostStreak : 0;
    }
}
