package com.byteboxcodes.byteboxbackend.entity;

import java.time.LocalDateTime;
import java.util.UUID;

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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "code_speed_completions",
        uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "level_number" }))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CodeSpeedLevelCompletion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "level_number", nullable = false)
    private Integer levelNumber;

    @Column(name = "best_wpm", nullable = false)
    private Integer bestWpm;

    @Column(name = "best_accuracy", nullable = false)
    private Integer bestAccuracy;

    @Column(name = "best_time_left_seconds", nullable = false)
    private Integer bestTimeLeftSeconds;

    @Column(name = "xp_awarded", nullable = false)
    private Integer xpAwarded;

    @Column(name = "completed_at", nullable = false)
    private LocalDateTime completedAt;
}
