package com.carbon.carbondet.dto;

public record EcoLevelInfo(
        int levelNumber,
        String levelName,
        int currentXp,
        int nextLevelXp,
        int prevLevelXp,
        double progressPercentage,
        String nextLevelName,
        int xpToNextLevel,
        boolean isMaxLevel
) {}
