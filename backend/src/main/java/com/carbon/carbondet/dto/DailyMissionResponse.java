package com.carbon.carbondet.dto;

public record DailyMissionResponse(
        String id,
        String title,
        String description,
        String category,
        int currentProgress,
        int targetProgress,
        boolean completed,
        int xpReward
) {}
