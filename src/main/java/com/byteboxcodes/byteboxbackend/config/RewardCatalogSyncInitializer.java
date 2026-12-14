package com.byteboxcodes.byteboxbackend.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.byteboxcodes.byteboxbackend.entity.ConditionType;
import com.byteboxcodes.byteboxbackend.entity.Reward;
import com.byteboxcodes.byteboxbackend.entity.RewardType;
import com.byteboxcodes.byteboxbackend.entity.User;
import com.byteboxcodes.byteboxbackend.repository.RewardRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Synchronizes the Byte Pass and Collectible Rewards catalog with PostgreSQL,
 * deactivates deprecated rewards, and reconciles user levels from total XP points.
 */
@Component
@RequiredArgsConstructor
public class RewardCatalogSyncInitializer implements ApplicationRunner {

    private final RewardRepository rewardRepository;
    private final UserRepository userRepository;

    private record RewardSpec(
            String value,
            String name,
            RewardType type,
            ConditionType conditionType,
            int conditionValue,
            ConditionType conditionType2,
            Integer conditionValue2,
            boolean premiumRequired) {
    }

    private static final List<RewardSpec> CATALOG = List.of(
            // ── Byte Pass Free Track Milestones (Levels 10–50) ──────────────
            new RewardSpec("first-try-ace", "First-Try Ace Crest", RewardType.TITLE,
                    ConditionType.LEVEL, 10, ConditionType.SOLVED, 10, false),
            new RewardSpec("bug-slayer", "Bug Slayer", RewardType.TITLE,
                    ConditionType.LEVEL, 20, ConditionType.SOLVED, 25, false),
            new RewardSpec("emerald-matrix-frame", "Emerald Matrix Frame", RewardType.AVATAR,
                    ConditionType.LEVEL, 30, ConditionType.SOLVED, 50, false),
            new RewardSpec("rising-coder", "\"Rising Coder\" Title", RewardType.TITLE,
                    ConditionType.LEVEL, 40, ConditionType.SOLVED, 80, false),
            new RewardSpec("algorithm-knight", "Algorithm Knight", RewardType.TITLE,
                    ConditionType.LEVEL, 50, ConditionType.SOLVED, 120, false),

            // ── Byte Pass PRO Track Milestones (Levels 10–50) ───────────────
            new RewardSpec("code-architect", "Code Architect (Animated)", RewardType.TITLE,
                    ConditionType.LEVEL, 10, ConditionType.SOLVED, 10, true),
            new RewardSpec("solar-flare-frame", "Solar Flare Frame", RewardType.AVATAR,
                    ConditionType.LEVEL, 20, ConditionType.SOLVED, 25, true),
            new RewardSpec("speed-demon", "Speed Demon (Animated)", RewardType.TITLE,
                    ConditionType.LEVEL, 30, ConditionType.SOLVED, 50, true),
            new RewardSpec("byte-guardian", "Byte Guardian Crest", RewardType.TITLE,
                    ConditionType.LEVEL, 40, ConditionType.SOLVED, 80, true),
            new RewardSpec("grandmaster-title", "Grandmaster (Animated)", RewardType.TITLE,
                    ConditionType.LEVEL, 50, ConditionType.SOLVED, 120, true),

            // ── Streak Collectible Badges (7, 15, 30 Day Streaks) ───────────
            new RewardSpec("streak-7", "7 Days Streak Badge", RewardType.TITLE,
                    ConditionType.STREAK, 7, null, null, false),
            new RewardSpec("streak-15", "15 Days Streak Badge", RewardType.TITLE,
                    ConditionType.STREAK, 15, null, null, false),
            new RewardSpec("streak-30", "30 Days Streak Badge", RewardType.TITLE,
                    ConditionType.STREAK, 30, null, null, false),

            // ── Additional Collectible Titles, Badges & Avatar Frames ───────
            new RewardSpec("night-owl", "Night Owl", RewardType.TITLE,
                    ConditionType.LEVEL, 12, ConditionType.SOLVED, 15, false),
            new RewardSpec("binary-titan", "Binary Titan Crest", RewardType.TITLE,
                    ConditionType.LEVEL, 32, ConditionType.SOLVED, 55, true),
            new RewardSpec("bytebox-elite", "ByteBox Elite Badge", RewardType.TITLE,
                    ConditionType.LEVEL, 36, ConditionType.SOLVED, 70, false),
            new RewardSpec("streak-legend", "Streak Legend (Animated)", RewardType.TITLE,
                    ConditionType.LEVEL, 42, ConditionType.SOLVED, 90, true),
            new RewardSpec("royal-gold-frame", "Royal Gold Frame", RewardType.AVATAR,
                    ConditionType.LEVEL, 45, ConditionType.SOLVED, 100, true));

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        syncRewardsCatalog();
        syncUsersLevelsAndEquippedRewards();
    }

    private void syncRewardsCatalog() {
        Map<String, RewardSpec> specByValue = new LinkedHashMap<>();
        for (RewardSpec spec : CATALOG) {
            specByValue.put(spec.value(), spec);
        }

        List<Reward> existingRewards = rewardRepository.findAll();
        Set<String> activeValues = specByValue.keySet();

        Map<String, Reward> primaryByValue = new LinkedHashMap<>();
        for (Reward existing : existingRewards) {
            String value = existing.getValue();
            if (!activeValues.contains(value) || primaryByValue.containsKey(value)) {
                if (existing.isActive()) {
                    existing.setActive(false);
                    rewardRepository.save(existing);
                }
                continue;
            }
            primaryByValue.put(value, existing);
        }

        for (RewardSpec spec : CATALOG) {
            Reward entity = primaryByValue.get(spec.value());
            if (entity == null) {
                entity = Reward.builder()
                        .value(spec.value())
                        .name(spec.name())
                        .type(spec.type())
                        .conditionType(spec.conditionType())
                        .conditionValue(spec.conditionValue())
                        .conditionType2(spec.conditionType2())
                        .conditionValue2(spec.conditionValue2())
                        .premiumRequired(spec.premiumRequired())
                        .active(true)
                        .build();
            } else {
                entity.setName(spec.name());
                entity.setType(spec.type());
                entity.setConditionType(spec.conditionType());
                entity.setConditionValue(spec.conditionValue());
                entity.setConditionType2(spec.conditionType2());
                entity.setConditionValue2(spec.conditionValue2());
                entity.setPremiumRequired(spec.premiumRequired());
                entity.setActive(true);
            }
            rewardRepository.save(entity);
        }
    }

    private void syncUsersLevelsAndEquippedRewards() {
        Set<String> validValues = CATALOG.stream()
                .map(RewardSpec::value)
                .collect(java.util.stream.Collectors.toSet());

        List<User> users = userRepository.findAll();
        for (User user : users) {
            boolean dirty = false;

            int totalPoints = user.getPoints() == null ? 0 : Math.max(0, user.getPoints());
            int expectedLevel = 1;
            int remainingXp = totalPoints;
            while (true) {
                int requiredXp = 10 + (expectedLevel * 3);
                if (remainingXp >= requiredXp) {
                    remainingXp -= requiredXp;
                    expectedLevel++;
                } else {
                    break;
                }
            }

            if (user.getLevel() == null || user.getLevel() != expectedLevel
                    || user.getLevelXp() == null || user.getLevelXp() != remainingXp) {
                user.setLevel(expectedLevel);
                user.setLevelXp(remainingXp);
                dirty = true;
            }

            if (user.getActiveTitle() != null && !validValues.contains(user.getActiveTitle())) {
                user.setActiveTitle(null);
                dirty = true;
            }
            if (user.getActiveAvatar() != null && !validValues.contains(user.getActiveAvatar())) {
                user.setActiveAvatar(null);
                dirty = true;
            }
            if (user.getActiveCard() != null) {
                user.setActiveCard(null);
                dirty = true;
            }

            if (dirty) {
                userRepository.save(user);
            }
        }
    }
}
