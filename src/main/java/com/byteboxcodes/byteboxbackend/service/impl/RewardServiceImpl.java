package com.byteboxcodes.byteboxbackend.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.byteboxcodes.byteboxbackend.dto.RewardResponse;
import com.byteboxcodes.byteboxbackend.entity.Reward;
import com.byteboxcodes.byteboxbackend.entity.User;
import com.byteboxcodes.byteboxbackend.entity.UserReward;
import com.byteboxcodes.byteboxbackend.repository.RewardRepository;
import com.byteboxcodes.byteboxbackend.repository.SubmissionRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRewardRepository;
import com.byteboxcodes.byteboxbackend.service.RewardService;
import com.byteboxcodes.byteboxbackend.util.LevelSyncUtil;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RewardServiceImpl implements RewardService {

    private final RewardRepository rewardRepository;
    private final UserRewardRepository userRewardRepository;
    private final UserRepository userRepository;
    private final SubmissionRepository submissionRepository;

    // ─────────────────────────────────────────────────────────────────────────
    // Helper: get current authenticated user
    // ─────────────────────────────────────────────────────────────────────────

    private User getCurrentUser() {
        String email = (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();

        return userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Check if user meets the reward condition
    // ─────────────────────────────────────────────────────────────────────────

    private boolean isEligible(User user, Reward reward) {
        // Check first condition (always required)
        if (!checkCondition(user, reward.getConditionType(), reward.getConditionValue())) {
            return false;
        }

        // Check second condition if present (AND logic)
        if (reward.getConditionType2() != null && reward.getConditionValue2() != null) {
            return checkCondition(user, reward.getConditionType2(), reward.getConditionValue2());
        }

        return true;
    }

    private void syncUserLevelFromPoints(User user) {
        if (LevelSyncUtil.syncFromTotalPoints(user)) {
            userRepository.save(user);
        }
    }

    private boolean checkCondition(User user, com.byteboxcodes.byteboxbackend.entity.ConditionType type, int target) {
        return switch (type) {
            case LEVEL -> (user.getLevel() == null ? 1 : user.getLevel()) >= target;
            case SOLVED -> submissionRepository.countSolvedProblems(user.getId()) >= target;
            case STREAK -> Math.max(user.getMaxStreak(), user.getEffectiveCurrentStreak()) >= target;
            case XP -> (user.getPoints() == null ? 0 : user.getPoints()) >= target;
        };
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Check if a reward is currently equipped by the user
    // ─────────────────────────────────────────────────────────────────────────

    private boolean isEquipped(User user, Reward reward) {
        return switch (reward.getType()) {
            case TITLE -> reward.getValue().equals(user.getActiveTitle());
            case AVATAR -> reward.getValue().equals(user.getActiveAvatar());
            case CARD -> reward.getValue().equals(user.getActiveCard());
            case BADGE, XP -> false; // Badges & XP are not equippable
        };
    }

    private List<RewardResponse> buildRewardsForUser(User user) {
        List<Reward> allRewards = rewardRepository.findByActiveTrue();
        if (allRewards.isEmpty()) {
            return List.of();
        }

        Set<String> claimedRewardIds = userRewardRepository.findByUser_Id(user.getId())
                .stream()
                .map(ur -> ur.getReward().getId())
                .collect(Collectors.toSet());

        return allRewards.stream()
                .map(reward -> RewardResponse.builder()
                        .id(reward.getId())
                        .name(reward.getName())
                        .type(reward.getType())
                        .value(reward.getValue())
                        .conditionType(reward.getConditionType())
                        .conditionValue(reward.getConditionValue())
                        .conditionType2(reward.getConditionType2())
                        .conditionValue2(reward.getConditionValue2())
                        .eligible(!reward.isShopOnly() && isEligible(user, reward))
                        .claimed(claimedRewardIds.contains(reward.getId()))
                        .equipped(isEquipped(user, reward))
                        .premiumRequired(reward.isPremiumRequired())
                        .shopOnly(reward.isShopOnly())
                        .build())
                .toList();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET /api/rewards/my — all rewards with eligible/claimed/equipped flags
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public List<RewardResponse> getMyRewards() {
        User user = getCurrentUser();
        syncUserLevelFromPoints(user);
        return buildRewardsForUser(user);
    }

    @Override
    @Transactional
    public List<RewardResponse> getPublicRewards(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found"));
        syncUserLevelFromPoints(user);
        return buildRewardsForUser(user);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // POST /api/rewards/claim/{rewardId}
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void claimReward(String rewardId) {
        User user = getCurrentUser();
        syncUserLevelFromPoints(user);

        Reward reward = rewardRepository.findById(rewardId)
                .orElseThrow(() -> new RuntimeException("Reward not found"));

        if (!reward.isActive()) {
            throw new RuntimeException("This reward is no longer available");
        }

        if (reward.isShopOnly()) {
            throw new RuntimeException("This reward can only be purchased in the ByteBox Shop");
        }

        if (reward.isPremiumRequired() && !user.isPremium()) {
            throw new RuntimeException("PRO Pass subscription is required to claim this reward");
        }

        if (userRewardRepository.existsByUser_IdAndReward_Id(user.getId(), rewardId)) {
            throw new RuntimeException("Reward already claimed");
        }

        if (!isEligible(user, reward)) {
            throw new RuntimeException("You don't meet the requirements for this reward");
        }

        UserReward userReward = UserReward.builder()
                .user(user)
                .reward(reward)
                .claimedAt(LocalDateTime.now())
                .build();

        userRewardRepository.save(userReward);

        // If XP type reward, grant bonus XP immediately on claim
        if (reward.getType() == com.byteboxcodes.byteboxbackend.entity.RewardType.XP) {
            int bonusXp = Integer.parseInt(reward.getValue());
            user.setPoints((user.getPoints() == null ? 0 : user.getPoints()) + bonusXp);
            user.setLevelXp((user.getLevelXp() == null ? 0 : user.getLevelXp()) + bonusXp);

            while (true) {
                int currentLevel = user.getLevel() == null ? 1 : user.getLevel();
                int requiredXp = 10 + (currentLevel * 3);
                if (user.getLevelXp() >= requiredXp) {
                    user.setLevelXp(user.getLevelXp() - requiredXp);
                    user.setLevel(currentLevel + 1);
                } else {
                    break;
                }
            }
            userRepository.save(user);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PUT /api/rewards/equip/{rewardId}
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void equipReward(String rewardId) {
        User user = getCurrentUser();

        Reward reward = rewardRepository.findById(rewardId)
                .orElseThrow(() -> new RuntimeException("Reward not found"));

        if (!userRewardRepository.existsByUser_IdAndReward_Id(user.getId(), rewardId)) {
            throw new RuntimeException("You must claim this reward before equipping it");
        }

        switch (reward.getType()) {
            case TITLE -> user.setActiveTitle(reward.getValue());
            case AVATAR -> user.setActiveAvatar(reward.getValue());
            case CARD -> user.setActiveCard(reward.getValue());
            case BADGE -> throw new RuntimeException("Badges cannot be equipped");
            case XP -> throw new RuntimeException("XP rewards cannot be equipped");
        }

        userRepository.save(user);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PUT /api/rewards/unequip/{rewardId}
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void unequipReward(String rewardId) {
        User user = getCurrentUser();

        Reward reward = rewardRepository.findById(rewardId)
                .orElseThrow(() -> new RuntimeException("Reward not found"));

        switch (reward.getType()) {
            case TITLE -> user.setActiveTitle(null);
            case AVATAR -> user.setActiveAvatar(null);
            case CARD -> user.setActiveCard(null);
            case BADGE -> throw new RuntimeException("Badges cannot be unequipped");
            case XP -> throw new RuntimeException("XP rewards cannot be unequipped");
        }

        userRepository.save(user);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // POST /api/rewards/streak-restore — one-time recovery of broken streak
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public Map<String, Object> restoreStreak() {
        User user = getCurrentUser();

        int availableRestores = user.getStreakRestoreCount();
        if (availableRestores <= 0) {
            throw new RuntimeException("No Streak Restores available. Collect one in Byte Pass or Shop.");
        }

        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        boolean brokenBeforeTodaySubmit = user.getCurrentStreak() > 0
                && user.getLastAcceptedDate() != null
                && ChronoUnit.DAYS.between(user.getLastAcceptedDate(), today) > 1;
        int savedLost = user.getLostStreak() == null ? 0 : user.getLostStreak();

        if (!brokenBeforeTodaySubmit && savedLost <= 0) {
            throw new RuntimeException("Your streak is already active — no recovery needed.");
        }

        int restoredStreak;
        if (brokenBeforeTodaySubmit) {
            restoredStreak = user.getCurrentStreak();
        } else {
            int todayProgress = today.equals(user.getLastAcceptedDate()) ? user.getCurrentStreak() : 0;
            restoredStreak = savedLost + todayProgress;
        }

        user.setStreakRestores(availableRestores - 1);
        user.setCurrentStreak(restoredStreak);
        if (restoredStreak > user.getMaxStreak()) {
            user.setMaxStreak(restoredStreak);
        }
        user.setLastAcceptedDate(today);
        user.setLostStreak(0);
        user.setLostStreakDate(null);

        userRepository.save(user);

        return Map.of(
                "currentStreak", user.getEffectiveCurrentStreak(),
                "maxStreak", user.getMaxStreak(),
                "streakRestores", user.getStreakRestoreCount(),
                "recoverableStreak", 0);
    }
}
