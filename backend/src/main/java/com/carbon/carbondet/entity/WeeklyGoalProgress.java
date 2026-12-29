package com.carbon.carbondet.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "weekly_goal_progress")
@Getter
@Setter
@NoArgsConstructor
public class WeeklyGoalProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "goal_id", nullable = false)
    private Goal goal;

    @Column(name = "week_number", nullable = false)
    private Integer weekNumber;

    @Column(name = "week_start_date", nullable = false)
    private LocalDate weekStartDate;

    @Column(name = "week_end_date", nullable = false)
    private LocalDate weekEndDate;

    @Column(name = "actual_emission", nullable = false)
    private BigDecimal actualEmission = BigDecimal.ZERO;

    @Column(name = "expected_emission", nullable = false)
    private BigDecimal expectedEmission = BigDecimal.ZERO;

    @Column(name = "reduction_percentage", nullable = false)
    private BigDecimal reductionPercentage = BigDecimal.ZERO;

    @Column(name = "progress_status", nullable = false)
    private String progressStatus = "ON_TRACK";

    @Column(name = "previous_week_emission")
    private BigDecimal previousWeekEmission;

    @Column(name = "cumulative_emission", nullable = false)
    private BigDecimal cumulativeEmission = BigDecimal.ZERO;

    @Column(name = "daily_average_emission", nullable = false)
    private BigDecimal dailyAverageEmission = BigDecimal.ZERO;

    @Column(name = "target_trend_emission", nullable = false)
    private BigDecimal targetTrendEmission = BigDecimal.ZERO;

    @CreationTimestamp
    @Column(name = "calculated_at")
    private OffsetDateTime calculatedAt;
}
