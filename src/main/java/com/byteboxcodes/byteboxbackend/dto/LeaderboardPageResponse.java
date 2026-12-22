package com.byteboxcodes.byteboxbackend.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LeaderboardPageResponse {
    private List<LeaderboardResponse> content;
    private List<LeaderboardResponse> topThree;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
}
