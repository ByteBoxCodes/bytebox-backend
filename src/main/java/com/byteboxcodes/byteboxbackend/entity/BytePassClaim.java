package com.byteboxcodes.byteboxbackend.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "byte_pass_claims", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "user_id", "level", "track" })
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BytePassClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private int level;

    @Column(nullable = false, length = 16)
    private String track; // "FREE" or "PASS"

    @Column(name = "reward_type", nullable = false, length = 32)
    private String rewardType; // "XP", "COINS", "STREAK_RESTORE"

    @Column(nullable = false)
    private int amount;

    @Column(name = "claimed_at", nullable = false)
    private LocalDateTime claimedAt;
}
