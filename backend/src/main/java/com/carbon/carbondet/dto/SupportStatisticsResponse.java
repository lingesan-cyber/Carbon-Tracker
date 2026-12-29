package com.carbon.carbondet.dto;

public record SupportStatisticsResponse(
        long totalTickets,
        long openTickets,
        long inProgressTickets,
        long resolvedTickets,
        long closedTickets,
        long highPriorityTickets
) {}
