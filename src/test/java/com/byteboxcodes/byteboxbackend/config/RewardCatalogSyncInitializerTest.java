package com.byteboxcodes.byteboxbackend.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import com.byteboxcodes.byteboxbackend.entity.ConditionType;
import com.byteboxcodes.byteboxbackend.entity.Reward;
import com.byteboxcodes.byteboxbackend.entity.RewardType;
import com.byteboxcodes.byteboxbackend.entity.User;
import com.byteboxcodes.byteboxbackend.repository.RewardRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRepository;

class RewardCatalogSyncInitializerTest {

    @Test
    void syncsCatalogDeactivatesDeprecatedAndReconcilesUserLevels() {
        Reward legacyDailyAce = Reward.builder()
                .id("legacy-1")
                .value("daily-ace")
                .name("Daily Ace Medallion")
                .type(RewardType.TITLE)
                .conditionType(ConditionType.LEVEL)
                .conditionValue(8)
                .active(true)
                .build();

        Reward existingBugSlayer = Reward.builder()
                .id("bug-slayer-id")
                .value("bug-slayer")
                .name("Old Bug Slayer")
                .type(RewardType.TITLE)
                .conditionType(ConditionType.LEVEL)
                .conditionValue(5)
                .active(true)
                .build();

        List<Reward> existingRewards = List.of(legacyDailyAce, existingBugSlayer);
        List<Reward> savedRewards = new ArrayList<>();

        RewardRepository rewardRepository = (RewardRepository) Proxy.newProxyInstance(
                RewardRepository.class.getClassLoader(),
                new Class<?>[] { RewardRepository.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "findAll" -> existingRewards;
                    case "save" -> {
                        Reward r = (Reward) args[0];
                        savedRewards.add(r);
                        yield r;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });

        // 30 total points: L1->L2 needs 13 (17 left), L2->L3 needs 16 (1 left) => Level 3, levelXp 1
        User staleUser = User.builder()
                .id(UUID.randomUUID())
                .email("player@example.com")
                .username("player")
                .password("hashed")
                .points(30)
                .level(1)
                .levelXp(0)
                .activeTitle("daily-ace")
                .activeAvatar("animated-border-frame")
                .activeCard("leaderboard-frame-basic")
                .enabled(true)
                .emailVerified(true)
                .build();

        List<User> savedUsers = new ArrayList<>();
        UserRepository userRepository = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[] { UserRepository.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "findAll" -> List.of(staleUser);
                    case "save" -> {
                        User u = (User) args[0];
                        savedUsers.add(u);
                        yield u;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });

        RewardCatalogSyncInitializer initializer = new RewardCatalogSyncInitializer(rewardRepository, userRepository);
        initializer.run(new DefaultApplicationArguments());

        // Deprecated reward deactivated
        assertFalse(legacyDailyAce.isActive());

        // Existing reward updated in place to Byte Pass Level 20 Free milestone
        assertEquals(20, existingBugSlayer.getConditionValue());
        assertEquals(25, existingBugSlayer.getConditionValue2());
        assertFalse(existingBugSlayer.isPremiumRequired());

        // Milestone updates (Level 30 -> 40, Level 40 -> 60, Level 50 -> 90)
        assertTrue(savedRewards.stream().anyMatch(r ->
                "emerald-matrix-frame".equals(r.getValue())
                        && r.getType() == RewardType.AVATAR
                        && r.getConditionValue() == 30
                        && Integer.valueOf(40).equals(r.getConditionValue2())));
        assertTrue(savedRewards.stream().anyMatch(r ->
                "rising-coder".equals(r.getValue())
                        && r.getType() == RewardType.TITLE
                        && r.getConditionValue() == 40
                        && Integer.valueOf(60).equals(r.getConditionValue2())));
        assertTrue(savedRewards.stream().anyMatch(r ->
                "algorithm-knight".equals(r.getValue())
                        && r.getType() == RewardType.BADGE
                        && r.getConditionValue() == 50
                        && Integer.valueOf(90).equals(r.getConditionValue2())));

        // Streak rewards (7, 15, 30, 50) & ByteBox Elite (100 solved)
        assertTrue(savedRewards.stream().anyMatch(r ->
                "streak-7".equals(r.getValue())
                        && r.getType() == RewardType.BADGE
                        && r.getConditionType() == ConditionType.STREAK
                        && r.getConditionValue() == 7));
        assertTrue(savedRewards.stream().anyMatch(r ->
                "streak-15".equals(r.getValue())
                        && r.getType() == RewardType.BADGE
                        && r.getConditionType() == ConditionType.STREAK
                        && r.getConditionValue() == 15));
        assertTrue(savedRewards.stream().anyMatch(r ->
                "streak-30".equals(r.getValue())
                        && r.getType() == RewardType.BADGE
                        && r.getConditionType() == ConditionType.STREAK
                        && r.getConditionValue() == 30));
        assertTrue(savedRewards.stream().anyMatch(r ->
                "streak-legend".equals(r.getValue())
                        && r.getType() == RewardType.TITLE
                        && r.getConditionType() == ConditionType.STREAK
                        && r.getConditionValue() == 50));
        assertTrue(savedRewards.stream().anyMatch(r ->
                "bytebox-elite".equals(r.getValue())
                        && r.getType() == RewardType.TITLE
                        && r.getConditionType() == ConditionType.SOLVED
                        && r.getConditionValue() == 100));

        // Shop-only collectibles (280 & 620 BC)
        assertTrue(savedRewards.stream().anyMatch(r ->
                "binary-titan".equals(r.getValue())
                        && r.getType() == RewardType.BADGE
                        && r.isShopOnly()
                        && r.getConditionValue() == 280));
        assertTrue(savedRewards.stream().anyMatch(r ->
                "royal-gold-frame".equals(r.getValue())
                        && r.getType() == RewardType.AVATAR
                        && r.isShopOnly()
                        && r.getConditionValue() == 620));

        // Existing player's level/XP reconciled and stale equipped rewards cleared
        assertEquals(3, staleUser.getLevel());
        assertEquals(1, staleUser.getLevelXp());
        assertNull(staleUser.getActiveTitle());
        assertNull(staleUser.getActiveAvatar());
        assertNull(staleUser.getActiveCard());
        assertEquals(1, savedUsers.size());
    }
}
