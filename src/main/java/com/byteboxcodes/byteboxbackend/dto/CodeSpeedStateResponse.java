package com.byteboxcodes.byteboxbackend.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CodeSpeedStateResponse {
    private boolean authenticated;
    private int highestUnlockedLevel;
    private int completedCount;
    private int totalLevels;
    private int totalXpEarned;
    private int userPoints;
    private int userLevel;
    private int userLevelXp;
    private List<CodeSpeedLevelDto> levels;
}
