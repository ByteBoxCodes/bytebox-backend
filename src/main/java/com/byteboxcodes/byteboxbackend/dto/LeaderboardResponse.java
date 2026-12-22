package com.byteboxcodes.byteboxbackend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LeaderboardResponse {
    private String username;
    private String name;
    private String avatarUrl;
    private Integer points;
    private Integer level;
    private Integer levelXp;
    private Long totalProblemsolved;
    private boolean isPremium;
    private String activeTitle;
    private String activeAvatar;
    private String activeCard;
    private Integer rank;

    public LeaderboardResponse(
            String username,
            String name,
            String avatarUrl,
            Integer points,
            Integer level,
            Integer levelXp,
            Long totalProblemsolved,
            boolean isPremium,
            String activeTitle,
            String activeAvatar,
            String activeCard) {
        this.username = username;
        this.name = name;
        this.avatarUrl = avatarUrl;
        this.points = points;
        this.level = level;
        this.levelXp = levelXp;
        this.totalProblemsolved = totalProblemsolved;
        this.isPremium = isPremium;
        this.activeTitle = activeTitle;
        this.activeAvatar = activeAvatar;
        this.activeCard = activeCard;
    }
}
