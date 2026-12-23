package com.byteboxcodes.byteboxbackend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CodeSpeedCompleteResponse {
    private int levelNumber;
    private boolean firstTimeClear;
    private int xpEarned;
    private int totalPoints;
    private int userLevel;
    private int userLevelXp;
    private int highestUnlockedLevel;
    private Integer unlockedNextLevel;
    private int bestWpm;
    private int bestAccuracy;
    private int bestTimeLeftSeconds;
}
