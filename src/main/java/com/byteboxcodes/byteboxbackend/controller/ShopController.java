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
            String rewardValue) {
    }

    public record RedeemRequest(String itemId) {
    }

    private static final Map<String, ShopItemSpec> CATALOG = Map.ofEntries(
            Map.entry("royal-gold-frame",
                    new ShopItemSpec("royal-gold-frame", "Royal Gold Frame", 620, "COLLECTIBLE", "Account Perk",
                            "royal-gold-frame")),
            Map.entry("binary-titan",
                    new ShopItemSpec("binary-titan", "Binary Titan Crest", 280, "COLLECTIBLE", "Account Perk",
                            "binary-titan")),
            Map.entry("amazon-500",
                    new ShopItemSpec("amazon-500", "Amazon Gift Card ₹500", 1500, "GIFT_CARD", "Instant Code", null)),
            Map.entry("amazon-1000",
                    new ShopItemSpec("amazon-1000", "Amazon Gift Card ₹1,000", 2800, "GIFT_CARD", "Instant Code",
                            null)),
            Map.entry("flipkart-500",
                    new ShopItemSpec("flipkart-500", "Flipkart e-Gift Voucher ₹500", 1500, "GIFT_CARD", "Instant Code",
                            null)),
            Map.entry("steam-500",
                    new ShopItemSpec("steam-500", "Steam Wallet Code ₹500", 1600, "GIFT_CARD", "Instant Code", null)),
            Map.entry("pro-50-coupon",
                    new ShopItemSpec("pro-50-coupon", "ByteBox PRO — 50% Off", 400, "COUPON", "Instant Code", null)),
            Map.entry("food-treat-250",
                    new ShopItemSpec("food-treat-250", "Food Delivery Coupon ₹250", 750, "COUPON", "Instant Code",
                            null)),
            Map.entry("course-400",
                    new ShopItemSpec("course-400", "Tech Course Discount ₹400", 900, "COUPON", "Instant Code", null)),
            Map.entry("bytebox-tshirt",
                    new ShopItemSpec("bytebox-tshirt", "ByteBox Developer Tee", 3200, "SWAG", "Shipping", null)),
            Map.entry("bytebox-stickers",
                    new ShopItemSpec("bytebox-stickers", "ByteBox Sticker Pack", 600, "SWAG", "Shipping", null)),
            Map.entry("desk-mat",
                    new ShopItemSpec("desk-mat", "Algorithmic Desk Mat", 2400, "SWAG", "Shipping", null)),
            Map.entry("pro-pass-1m",
                    new ShopItemSpec("pro-pass-1m", "1 Month ByteBox PRO Pass", 1200, "PERK", "Account Perk", null)),
            Map.entry("streak-restore-pack",
                    new ShopItemSpec("streak-restore-pack", "Streak Restore Pack (2×)", 350, "PERK", "Account Perk",
                            null)));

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

        if ("streak-restore-pack".equals(spec.id())) {
            user.setStreakRestores(user.getStreakRestoreCount() + 2);
        } else if ("pro-pass-1m".equals(spec.id())) {
            user.setPremium(true);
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
