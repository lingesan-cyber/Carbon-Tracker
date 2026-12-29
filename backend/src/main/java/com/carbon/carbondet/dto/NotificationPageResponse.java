package com.carbon.carbondet.dto;

import java.util.List;

public record NotificationPageResponse(
        List<NotificationResponse> items,
        long unreadCount,
        long totalElements,
        int totalPages,
        int page,
        int size
) {}
