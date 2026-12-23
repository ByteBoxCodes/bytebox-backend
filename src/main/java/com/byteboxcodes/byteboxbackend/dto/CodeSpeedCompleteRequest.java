package com.byteboxcodes.byteboxbackend.dto;

import lombok.Data;

@Data
public class CodeSpeedCompleteRequest {
    private int levelNumber;
    private int elapsedSeconds;
    private int wpm;
    private int accuracy;
    private String typedCode;
}
