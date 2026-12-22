package com.byteboxcodes.byteboxbackend.config;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.byteboxcodes.byteboxbackend.entity.ConditionType;
import com.byteboxcodes.byteboxbackend.entity.Reward;
import com.byteboxcodes.byteboxbackend.entity.RewardType;
import com.byteboxcodes.byteboxbackend.entity.User;
import com.byteboxcodes.byteboxbackend.repository.RewardRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRepository;
import com.byteboxcodes.byteboxbackend.util.LevelSyncUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Synchronizes PostgreSQL enum check constraints, the Byte Pass and Collectible
 * Rewards catalog, and user levels from total XP points.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RewardCatalogSyncInitializer implements ApplicationRunner {

    private final RewardRepository rewardRepository;
    private final UserRepository userRepository;

    @Autowired(required = false)
    private DataSource dataSource;

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    private record RewardSpec(
            String value,
            String name,
            RewardType type,
            ConditionType conditionType,
            int conditionValue,
            ConditionType conditionType2,
            Integer conditionValue2,
            boolean premiumRequired,
            boolean shopOnly) {
    }

    private static final List<RewardSpec> CATALOG = List.of(
            // ── Byte Pass Free Track Milestones (Levels 10–50) ──────────────
            new RewardSpec("first-try-ace", "First-Try Ace Crest", RewardType.BADGE,
                    ConditionType.LEVEL, 10, ConditionType.SOLVED, 10, false, false),
            new RewardSpec("bug-slayer", "Bug Slayer", RewardType.TITLE,
                    ConditionType.LEVEL, 20, ConditionType.SOLVED, 25, false, false),
            new RewardSpec("emerald-matrix-frame", "Emerald Matrix Frame", RewardType.AVATAR,
                    ConditionType.LEVEL, 30, ConditionType.SOLVED, 40, false, false),
            new RewardSpec("rising-coder", "\"Rising Coder\" Title", RewardType.TITLE,
                    ConditionType.LEVEL, 40, ConditionType.SOLVED, 60, false, false),
            new RewardSpec("algorithm-knight", "Algorithm Knight", RewardType.BADGE,
                    ConditionType.LEVEL, 50, ConditionType.SOLVED, 90, false, false),

            // ── Byte Pass PRO Track Milestones (Levels 10–50) ───────────────
            new RewardSpec("code-architect", "Code Architect (Animated)", RewardType.TITLE,
                    ConditionType.LEVEL, 10, ConditionType.SOLVED, 10, true, false),
            new RewardSpec("solar-flare-frame", "Solar Flare Frame", RewardType.AVATAR,
                    ConditionType.LEVEL, 20, ConditionType.SOLVED, 25, true, false),
            new RewardSpec("speed-demon", "Speed Demon (Animated)", RewardType.TITLE,
                    ConditionType.LEVEL, 30, ConditionType.SOLVED, 40, true, false),
            new RewardSpec("byte-guardian", "Byte Guardian Crest", RewardType.BADGE,
                    ConditionType.LEVEL, 40, ConditionType.SOLVED, 60, true, false),
            new RewardSpec("grandmaster-title", "Grandmaster (Animated)", RewardType.TITLE,
                    ConditionType.LEVEL, 50, ConditionType.SOLVED, 90, true, false),

            // ── Streak Collectible Badges (7, 15, 30, 50 Day Streaks) ───────
            new RewardSpec("streak-7", "7 Days Streak Badge", RewardType.BADGE,
                    ConditionType.STREAK, 7, null, null, false, false),
            new RewardSpec("streak-15", "15 Days Streak Badge", RewardType.BADGE,
                    ConditionType.STREAK, 15, null, null, false, false),
            new RewardSpec("streak-30", "30 Days Streak Badge", RewardType.BADGE,
                    ConditionType.STREAK, 30, null, null, false, false),
            new RewardSpec("streak-legend", "Streak Legend (Animated)", RewardType.TITLE,
                    ConditionType.STREAK, 50, null, null, false, false),

            // ── Additional Collectibles & Shop Exclusives ───────────────────
            new RewardSpec("night-owl", "Night Owl", RewardType.TITLE,
                    ConditionType.LEVEL, 12, ConditionType.SOLVED, 15, false, false),
            new RewardSpec("bytebox-elite", "ByteBox Elite Badge", RewardType.TITLE,
                    ConditionType.SOLVED, 100, null, null, false, false),
            new RewardSpec("binary-titan", "Binary Titan Crest", RewardType.BADGE,
                    ConditionType.XP, 280, null, null, false, true),
            new RewardSpec("royal-gold-frame", "Royal Gold Frame", RewardType.AVATAR,
                    ConditionType.XP, 620, null, null, false, true));

    @Override
    public void run(ApplicationArguments args) {
        ensurePostgresRewardConstraintsUpToDate();

        Runnable syncTask = () -> {
            syncRewardsCatalog();
            syncUsersLevelsAndEquippedRewards();
        };

        if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status -> syncTask.run());
        } else {
            syncTask.run();
        }
    }

    private void ensurePostgresRewardConstraintsUpToDate() {
        if (dataSource == null) {
            return;
        }
        try (Connection conn = dataSource.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            if (product == null || !product.toLowerCase().contains("postgresql")) {
                return;
            }
            if (!conn.getAutoCommit()) {
                conn.setAutoCommit(true);
            }

            List<String> constraintNames = new ArrayList<>();
            try (Statement st = conn.createStatement();
                    ResultSet rs = st.executeQuery(
                            "SELECT c.conname FROM pg_constraint c "
                                    + "JOIN pg_class t ON c.conrelid = t.oid "
                                    + "WHERE t.relname = 'rewards' AND c.contype = 'c'")) {
                while (rs.next()) {
                    constraintNames.add(rs.getString(1));
                }
            }

            try (Statement st = conn.createStatement()) {
                for (String name : constraintNames) {
                    String escaped = "\"" + name.replace("\"", "\"\"") + "\"";
                    st.execute("ALTER TABLE rewards DROP CONSTRAINT IF EXISTS " + escaped);
                }
                st.execute(
                        "ALTER TABLE rewards ADD CONSTRAINT rewards_type_check "
                                + "CHECK (type IN ('TITLE', 'AVATAR', 'BADGE', 'CARD', 'XP'))");
                st.execute(
                        "ALTER TABLE rewards ADD CONSTRAINT rewards_condition_type_check "
                                + "CHECK (condition_type IN ('LEVEL', 'SOLVED', 'STREAK', 'XP'))");
                st.execute(
                        "ALTER TABLE rewards ADD CONSTRAINT rewards_condition_type2_check "
                                + "CHECK (condition_type2 IS NULL OR condition_type2 IN ('LEVEL', 'SOLVED', 'STREAK', 'XP'))");
            }
            log.info("Synchronized PostgreSQL check constraints on rewards table");
        } catch (Exception ex) {
            log.warn("Could not refresh PostgreSQL rewards check constraints: {}", ex.getMessage());
        }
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
                        .shopOnly(spec.shopOnly())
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
                entity.setShopOnly(spec.shopOnly());
                entity.setActive(true);
            }
            rewardRepository.save(entity);
        }
    }

    private void syncUsersLevelsAndEquippedRewards() {
        Set<String> validTitleValues = CATALOG.stream()
                .filter(s -> s.type() == RewardType.TITLE)
                .map(RewardSpec::value)
                .collect(java.util.stream.Collectors.toSet());
        Set<String> validAvatarValues = CATALOG.stream()
                .filter(s -> s.type() == RewardType.AVATAR)
                .map(RewardSpec::value)
                .collect(java.util.stream.Collectors.toSet());

        List<User> users = userRepository.findAll();
        for (User user : users) {
            boolean dirty = LevelSyncUtil.syncFromTotalPoints(user);

            if (user.getActiveTitle() != null && !validTitleValues.contains(user.getActiveTitle())) {
                user.setActiveTitle(null);
                dirty = true;
            }
            if (user.getActiveAvatar() != null && !validAvatarValues.contains(user.getActiveAvatar())) {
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
