package com.carbon.carbondet.dto;

import java.util.List;

public record DailyRoutineHistoryPageResponse(
        List<DailyRoutineExecutionResponse> items,
        long totalElements,
        int totalPages,
        int page,
        int size
) {}
