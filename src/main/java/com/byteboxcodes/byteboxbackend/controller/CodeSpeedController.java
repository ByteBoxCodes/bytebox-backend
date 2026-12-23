package com.byteboxcodes.byteboxbackend.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.byteboxcodes.byteboxbackend.dto.ApiResponse;
import com.byteboxcodes.byteboxbackend.dto.CodeSpeedCompleteRequest;
import com.byteboxcodes.byteboxbackend.dto.CodeSpeedCompleteResponse;
import com.byteboxcodes.byteboxbackend.dto.CodeSpeedStateResponse;
import com.byteboxcodes.byteboxbackend.service.CodeSpeedService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/code-speed")
@RequiredArgsConstructor
public class CodeSpeedController {

    private final CodeSpeedService codeSpeedService;

    @GetMapping("/levels")
    public ApiResponse<CodeSpeedStateResponse> getLevels() {
        return ApiResponse.<CodeSpeedStateResponse>builder()
                .success(true)
                .message("Code Speed levels fetched successfully")
                .data(codeSpeedService.getState())
                .build();
    }

    @PostMapping("/complete")
    public ApiResponse<CodeSpeedCompleteResponse> completeLevel(@RequestBody CodeSpeedCompleteRequest request) {
        CodeSpeedCompleteResponse result = codeSpeedService.completeLevel(request);
        String msg = result.isFirstTimeClear()
                ? "Level " + result.getLevelNumber() + " cleared! +" + result.getXpEarned() + " XP earned."
                : "Level " + result.getLevelNumber() + " completed!";

        return ApiResponse.<CodeSpeedCompleteResponse>builder()
                .success(true)
                .message(msg)
                .data(result)
                .build();
    }
}
