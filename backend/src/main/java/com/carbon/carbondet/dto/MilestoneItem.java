package com.carbon.carbondet.dto;

import java.time.LocalDate;

public record MilestoneItem(
        String title,
        String description,
        boolean achieved,
        LocalDate achievedDate,
        String icon
) {}
