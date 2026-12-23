package com.byteboxcodes.byteboxbackend.controller;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.byteboxcodes.byteboxbackend.dto.ApiResponse;
import com.byteboxcodes.byteboxbackend.entity.BytePassClaim;
import com.byteboxcodes.byteboxbackend.entity.ConditionType;
import com.byteboxcodes.byteboxbackend.entity.Reward;
import com.byteboxcodes.byteboxbackend.entity.User;
import com.byteboxcodes.byteboxbackend.entity.UserReward;
import com.byteboxcodes.byteboxbackend.repository.BytePassClaimRepository;
import com.byteboxcodes.byteboxbackend.repository.RewardRepository;
import com.byteboxcodes.byteboxbackend.repository.SubmissionRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRewardRepository;
import com.byteboxcodes.byteboxbackend.util.LevelSyncUtil;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/byte-pass")
@RequiredArgsConstructor
public class BytePassController {

    private final BytePassClaimRepository bytePassClaimRepository;
    private final UserRepository userRepository;
    private final RewardRepository rewardRepository;
    private final UserRewardRepository userRewardRepository;
    private final SubmissionRepository submissionRepository;

    private record PassCycleItem(String rewardType, int amount) {
    }

    public record ClaimPassRequest(int level, String track) {
    }

    private static final Set<Integer> MILESTONE_LEVELS = Set.of(10, 20, 30, 40, 50);

    private static final Set<String> PASS_MILESTONE_VALUES = Set.of(
            "first-try-ace",
            "bug-slayer",
            "emerald-matrix-frame",
            "rising-coder",
            "algorithm-knight",
            "code-architect",
            "solar-flare-frame",
            "speed-demon",
            "byte-guardian",
            "grandmaster-title");

    private static final List<PassCycleItem> FREE_CYCLE = List.of(
            new PassCycleItem("XP", 10),
            new PassCycleItem("COINS", 25),
            new PassCycleItem("XP", 15),
            new PassCycleItem("COINS", 40),
            new PassCycleItem("STREAK_RESTORE", 1),
            new PassCycleItem("XP", 20),
            new PassCycleItem("COINS", 50),
            new PassCycleItem("XP", 25),
            new PassCycleItem("XP", 35));

    private static final List<PassCycleItem> PASS_CYCLE = List.of(
            new PassCycleItem("XP", 30),
            new PassCycleItem("COINS", 75),
            new PassCycleItem("XP", 40),
            new PassCycleItem("COINS", 100),
            new PassCycleItem("STREAK_RESTORE", 2),
            new PassCycleItem("XP", 50),
            new PassCycleItem("COINS", 150),
            new PassCycleItem("XP", 65),
            new PassCycleItem("COINS", 200));

    private User getCurrentUser() {
        String email = (String) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    private PassCycleItem resolveNonMilestoneReward(int level, String track) {
        if (level < 1 || level > 50 || MILESTONE_LEVELS.contains(level)) {
            throw new RuntimeException("Invalid non-milestone Byte Pass level: " + level);
        }

        if ("PASS".equals(track)) {
            return PASS_CYCLE.get((level - 1) % PASS_CYCLE.size());
        }

        if ("FREE".equals(track)) {
            int cursor = 0;
            for (int lvl = 1; lvl <= 50; lvl++) {
                if (MILESTONE_LEVELS.contains(lvl))
                    continue;
                boolean hasFree = lvl == 1 || lvl % 3 == 0 || lvl % 5 == 0;
                if (hasFree) {
                    PassCycleItem item = FREE_CYCLE.get(cursor % FREE_CYCLE.size());
                    if (lvl == level) {
                        return item;
                    }
                    cursor++;
                } else if (lvl == level) {
                    throw new RuntimeException("No Free track reward at level " + level);
                }
            }
        }

        throw new RuntimeException("Invalid Byte Pass track: " + track);
    }

    private void applyCycleReward(User user, PassCycleItem item) {
        switch (item.rewardType()) {
            case "XP" -> {
                user.setPoints((user.getPoints() == null ? 0 : user.getPoints()) + item.amount());
                LevelSyncUtil.syncFromTotalPoints(user);
            }
            case "COINS" -> user.setBonusCoins((user.getBonusCoins() == null ? 0 : user.getBonusCoins()) + item.amount());
            case "STREAK_RESTORE" -> user.setStreakRestores(user.getStreakRestoreCount() + item.amount());
            default -> throw new RuntimeException("Unsupported Byte Pass reward type");
        }
    }

    private boolean isMilestoneEligible(User user, Reward reward, long solvedCount) {
        if (reward.isShopOnly() || !reward.isActive()) {
            return false;
        }
        if (reward.isPremiumRequired() && !user.isPremium()) {
            return false;
        }
        if (!checkCondition(user, reward.getConditionType(), reward.getConditionValue(), solvedCount)) {
            return false;
        }
        if (reward.getConditionType2() != null && reward.getConditionValue2() != null) {
            return checkCondition(user, reward.getConditionType2(), reward.getConditionValue2(), solvedCount);
        }
        return true;
    }

    private boolean checkCondition(User user, ConditionType type, int target, long solvedCount) {
        return switch (type) {
            case LEVEL -> (user.getLevel() == null ? 1 : user.getLevel()) >= target;
            case SOLVED -> solvedCount >= target;
            case STREAK -> Math.max(user.getMaxStreak(), user.getEffectiveCurrentStreak()) >= target;
            case XP -> (user.getPoints() == null ? 0 : user.getPoints()) >= target;
        };
    }

    @GetMapping("/claims")
    @Transactional
    public ApiResponse<Map<String, Object>> getMyPassClaims() {
        User user = getCurrentUser();
        if (LevelSyncUtil.syncFromTotalPoints(user)) {
            userRepository.save(user);
        }

        List<Map<String, Object>> claims = bytePassClaimRepository.findByUser_Id(user.getId())
                .stream()
                .map(c -> Map.<String, Object>of(
                        "level", c.getLevel(),
                        "track", c.getTrack(),
                        "rewardType", c.getRewardType(),
                        "amount", c.getAmount()))
                .toList();

        return ApiResponse.<Map<String, Object>>builder()
                .success(true)
                .message("Byte Pass claims fetched")
                .data(Map.of(
                        "claims", claims,
                        "streakRestores", user.getStreakRestoreCount(),
                        "recoverableStreak", user.getRecoverableStreakCount(),
                        "byteCoins", user.getAvailableByteCoins()))
                .build();
    }

    @PostMapping("/claim")
    @Transactional
    public ApiResponse<Map<String, Object>> claimTierReward(@RequestBody ClaimPassRequest request) {
        User user = getCurrentUser();
        LevelSyncUtil.syncFromTotalPoints(user);

        String track = request.track() == null ? "" : request.track().trim().toUpperCase();
        int level = request.level();

        if ("PASS".equals(track) && !user.isPremium()) {
            throw new RuntimeException("PRO Pass subscription required to claim Pass rewards");
        }

        int userLevel = user.getLevel() == null ? 1 : user.getLevel();
        if (userLevel < level) {
            throw new RuntimeException("Reach Level " + level + " to claim this Byte Pass reward");
        }

        if (bytePassClaimRepository.existsByUser_IdAndLevelAndTrack(user.getId(), level, track)) {
            throw new RuntimeException("Byte Pass reward already claimed");
        }

        PassCycleItem item = resolveNonMilestoneReward(level, track);
        applyCycleReward(user, item);

        userRepository.save(user);
        bytePassClaimRepository.save(BytePassClaim.builder()
                .user(user)
                .level(level)
                .track(track)
                .rewardType(item.rewardType())
                .amount(item.amount())
                .claimedAt(LocalDateTime.now())
                .build());

        return ApiResponse.<Map<String, Object>>builder()
                .success(true)
                .message("Byte Pass reward claimed")
                .data(Map.of(
                        "level", level,
                        "track", track,
                        "rewardType", item.rewardType(),
                        "amount", item.amount(),
                        "streakRestores", user.getStreakRestoreCount(),
                        "byteCoins", user.getAvailableByteCoins(),
                        "points", user.getPoints(),
                        "levelAfter", user.getLevel()))
                .build();
    }

    @PostMapping("/claim-all")
    @Transactional
    public ApiResponse<Map<String, Object>> claimAllPassRewards() {
        User user = getCurrentUser();
        LevelSyncUtil.syncFromTotalPoints(user);

        Set<String> alreadyClaimedTiers = new HashSet<>();
        bytePassClaimRepository.findByUser_Id(user.getId())
                .forEach(c -> alreadyClaimedTiers.add(c.getLevel() + "-" + c.getTrack()));

        List<BytePassClaim> newTierClaims = new ArrayList<>();
        int xpEarned = 0;
        int coinsEarned = 0;
        int restoresEarned = 0;
        LocalDateTime now = LocalDateTime.now();

        boolean claimedInPass;
        do {
            claimedInPass = false;
            int userLevel = user.getLevel() == null ? 1 : user.getLevel();
            int freeCursor = 0;

            for (int lvl = 1; lvl <= 50; lvl++) {
                if (MILESTONE_LEVELS.contains(lvl)) {
                    continue;
                }

                boolean hasFree = lvl == 1 || lvl % 3 == 0 || lvl % 5 == 0;
                if (hasFree) {
                    PassCycleItem freeItem = FREE_CYCLE.get(freeCursor % FREE_CYCLE.size());
                    freeCursor++;
                    String freeKey = lvl + "-FREE";
                    if (userLevel >= lvl && !alreadyClaimedTiers.contains(freeKey)) {
                        applyCycleReward(user, freeItem);
                        alreadyClaimedTiers.add(freeKey);
                        newTierClaims.add(BytePassClaim.builder()
                                .user(user)
                                .level(lvl)
                                .track("FREE")
                                .rewardType(freeItem.rewardType())
                                .amount(freeItem.amount())
                                .claimedAt(now)
                                .build());
                        switch (freeItem.rewardType()) {
                            case "XP" -> xpEarned += freeItem.amount();
                            case "COINS" -> coinsEarned += freeItem.amount();
                            case "STREAK_RESTORE" -> restoresEarned += freeItem.amount();
                        }
                        claimedInPass = true;
                        userLevel = user.getLevel() == null ? 1 : user.getLevel();
                    }
                }

                if (user.isPremium()) {
                    PassCycleItem passItem = PASS_CYCLE.get((lvl - 1) % PASS_CYCLE.size());
                    String passKey = lvl + "-PASS";
                    if (userLevel >= lvl && !alreadyClaimedTiers.contains(passKey)) {
                        applyCycleReward(user, passItem);
                        alreadyClaimedTiers.add(passKey);
                        newTierClaims.add(BytePassClaim.builder()
                                .user(user)
                                .level(lvl)
                                .track("PASS")
                                .rewardType(passItem.rewardType())
                                .amount(passItem.amount())
                                .claimedAt(now)
                                .build());
                        switch (passItem.rewardType()) {
                            case "XP" -> xpEarned += passItem.amount();
                            case "COINS" -> coinsEarned += passItem.amount();
                            case "STREAK_RESTORE" -> restoresEarned += passItem.amount();
                        }
                        claimedInPass = true;
                        userLevel = user.getLevel() == null ? 1 : user.getLevel();
                    }
                }
            }
        } while (claimedInPass);

        // Claim any eligible unclaimed Byte Pass milestone collectibles
        Set<String> claimedRewardIds = new HashSet<>();
        userRewardRepository.findByUser_Id(user.getId())
                .forEach(ur -> claimedRewardIds.add(ur.getReward().getId()));

        long solvedCount = submissionRepository.countSolvedProblems(user.getId());
        List<UserReward> newMilestoneClaims = new ArrayList<>();
        for (Reward reward : rewardRepository.findByActiveTrue()) {
            if (!PASS_MILESTONE_VALUES.contains(reward.getValue())) {
                continue;
            }
            if (claimedRewardIds.contains(reward.getId())) {
                continue;
            }
            if (isMilestoneEligible(user, reward, solvedCount)) {
                claimedRewardIds.add(reward.getId());
                newMilestoneClaims.add(UserReward.builder()
                        .user(user)
                        .reward(reward)
                        .claimedAt(now)
                        .build());
            }
        }

        if (!newTierClaims.isEmpty()) {
            bytePassClaimRepository.saveAll(newTierClaims);
        }
        if (!newMilestoneClaims.isEmpty()) {
            userRewardRepository.saveAll(newMilestoneClaims);
        }
        if (!newTierClaims.isEmpty() || !newMilestoneClaims.isEmpty()) {
            userRepository.save(user);
        }

        int totalClaimed = newTierClaims.size() + newMilestoneClaims.size();
        return ApiResponse.<Map<String, Object>>builder()
                .success(true)
                .message(totalClaimed > 0
                        ? "Collected " + totalClaimed + " Byte Pass rewards"
                        : "No unclaimed rewards available")
                .data(Map.of(
                        "totalClaimed", totalClaimed,
                        "claimedTierCount", newTierClaims.size(),
                        "claimedMilestoneCount", newMilestoneClaims.size(),
                        "xpEarned", xpEarned,
                        "coinsEarned", coinsEarned,
                        "restoresEarned", restoresEarned,
                        "streakRestores", user.getStreakRestoreCount(),
                        "byteCoins", user.getAvailableByteCoins(),
                        "points", user.getPoints(),
                        "levelAfter", user.getLevel()))
                .build();
    }
}
