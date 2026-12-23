package com.byteboxcodes.byteboxbackend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CodeSpeedLevelDto {
    private int levelNumber;
    private String title;
    private String difficulty;
    private String language;
    private int timeLimitSeconds;
    private int xpReward;
    private String snippet;
    private boolean unlocked;
    private boolean completed;
    private Integer bestWpm;
    private Integer bestAccuracy;
    private Integer bestTimeLeftSeconds;
}
