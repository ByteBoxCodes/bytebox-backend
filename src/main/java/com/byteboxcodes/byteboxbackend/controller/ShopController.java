package com.byteboxcodes.byteboxbackend.controller;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.byteboxcodes.byteboxbackend.dto.ApiResponse;
import com.byteboxcodes.byteboxbackend.entity.Reward;
import com.byteboxcodes.byteboxbackend.entity.ShopRedemption;
import com.byteboxcodes.byteboxbackend.entity.User;
import com.byteboxcodes.byteboxbackend.entity.UserReward;
import com.byteboxcodes.byteboxbackend.repository.RewardRepository;
import com.byteboxcodes.byteboxbackend.repository.ShopRedemptionRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRewardRepository;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/shop")
@RequiredArgsConstructor
public class ShopController {

    private final ShopRedemptionRepository shopRedemptionRepository;
    private final UserRepository userRepository;
    private final RewardRepository rewardRepository;
    private final UserRewardRepository userRewardRepository;

    private record ShopItemSpec(String id, String title, int cost, String category, String deliveryType,
            String rewardValue, int streakRestores) {
    }

    public record RedeemRequest(String itemId) {
    }

    private static final Map<String, ShopItemSpec> CATALOG = Map.ofEntries(
            Map.entry("binary-titan",
                    new ShopItemSpec("binary-titan", "Binary Titan Crest", 280, "COLLECTIBLE", "Account Perk",
                            "binary-titan", 0)),
            Map.entry("royal-gold-frame",
                    new ShopItemSpec("royal-gold-frame", "Royal Gold Frame", 620, "COLLECTIBLE", "Account Perk",
                            "royal-gold-frame", 0)),
            Map.entry("streak-restore",
                    new ShopItemSpec("streak-restore", "Streak Restore", 70, "PERK", "Account Perk",
                            null, 1)),
            Map.entry("google-play-99",
                    new ShopItemSpec("google-play-99", "Google Play Redeem Code ₹99", 1000, "GIFT_CARD",
                            "Instant Code", null, 0)));

    private User getCurrentUser() {
        String email = (String) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    private String generateCode(String itemId) {
        String prefix = itemId.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
        prefix = prefix.length() >= 4 ? prefix.substring(0, 4) : String.format("%-4s", prefix).replace(' ', 'X');
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return "BB-" + prefix + "-" + suffix;
    }

    @GetMapping("/my")
    public ApiResponse<Map<String, Object>> getMyShopData() {
        User user = getCurrentUser();
        List<Map<String, Object>> records = shopRedemptionRepository
                .findByUser_IdOrderByRedeemedAtDesc(user.getId())
                .stream()
                .map(r -> {
                    Map<String, Object> map = new java.util.LinkedHashMap<>();
                    map.put("id", r.getId().toString());
                    map.put("itemId", r.getItemId());
                    map.put("title", r.getTitle());
                    map.put("cost", r.getCost());
                    map.put("category", r.getCategory());
                    map.put("redeemedAt", r.getRedeemedAt().toString());
                    if (r.getCode() != null) {
                        map.put("code", r.getCode());
                    }
                    map.put("status", r.getStatus());
                    return map;
                })
                .toList();

        return ApiResponse.<Map<String, Object>>builder()
                .success(true)
                .message("Shop redemptions fetched")
                .data(Map.of(
                        "availableCoins", user.getAvailableByteCoins(),
                        "redemptions", records))
                .build();
    }

    @PostMapping("/redeem")
    @Transactional
    public ApiResponse<Map<String, Object>> redeemShopItem(@RequestBody RedeemRequest request) {
        User user = getCurrentUser();
        ShopItemSpec spec = CATALOG.get(request.itemId());
        if (spec == null) {
            throw new RuntimeException("Unknown shop item: " + request.itemId());
        }

        if ("COLLECTIBLE".equals(spec.category())
                && shopRedemptionRepository.existsByUser_IdAndItemId(user.getId(), spec.id())) {
            throw new RuntimeException("You already own this collectible");
        }

        int available = user.getAvailableByteCoins();
        if (available < spec.cost()) {
            throw new RuntimeException("Not enough Byte Coins. Need " + spec.cost() + " BC");
        }

        user.setSpentCoins((user.getSpentCoins() == null ? 0 : user.getSpentCoins()) + spec.cost());

        if (spec.streakRestores() > 0) {
            user.setStreakRestores(user.getStreakRestoreCount() + spec.streakRestores());
        }

        if (spec.rewardValue() != null) {
            List<Reward> matches = rewardRepository.findAllByValue(spec.rewardValue());
            Reward reward = matches.stream().filter(Reward::isActive).findFirst()
                    .orElseThrow(() -> new RuntimeException("Collectible reward not found in catalog"));
            if (!userRewardRepository.existsByUser_IdAndReward_Id(user.getId(), reward.getId())) {
                userRewardRepository.save(UserReward.builder()
                        .user(user)
                        .reward(reward)
                        .claimedAt(LocalDateTime.now())
                        .build());
            }
        }

        userRepository.save(user);

        String status = switch (spec.deliveryType()) {
            case "Instant Code" -> "Code Ready";
            case "Account Perk" -> "Activated";
            default -> "Processing";
        };

        ShopRedemption saved = shopRedemptionRepository.save(ShopRedemption.builder()
                .user(user)
                .itemId(spec.id())
                .title(spec.title())
                .cost(spec.cost())
                .category(spec.category())
                .code("Instant Code".equals(spec.deliveryType()) ? generateCode(spec.id()) : null)
                .status(status)
                .redeemedAt(LocalDateTime.now())
                .build());

        var recordMap = new java.util.LinkedHashMap<String, Object>();
        recordMap.put("id", saved.getId().toString());
        recordMap.put("itemId", saved.getItemId());
        recordMap.put("title", saved.getTitle());
        recordMap.put("cost", saved.getCost());
        recordMap.put("category", saved.getCategory());
        recordMap.put("redeemedAt", saved.getRedeemedAt().toString());
        if (saved.getCode() != null) {
            recordMap.put("code", saved.getCode());
        }
        recordMap.put("status", saved.getStatus());

        return ApiResponse.<Map<String, Object>>builder()
                .success(true)
                .message("Redeemed " + spec.title())
                .data(Map.of(
                        "availableCoins", user.getAvailableByteCoins(),
                        "streakRestores", user.getStreakRestoreCount(),
                        "record", recordMap))
                .build();
    }
}
