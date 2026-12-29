package com.carbon.carbondet.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.carbon.carbondet.enums.GoalStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "goals")
@Getter
@Setter
@NoArgsConstructor
public class Goal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    private String title;

    private String description;

    @Column(name = "target_value")
    private BigDecimal targetValue;

    @Column(name = "current_value")
    private BigDecimal currentValue = BigDecimal.ZERO;

    private String unit;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "target_reduction_percentage")
    private BigDecimal targetReductionPercentage;

    @Column(name = "baseline_emissions")
    private BigDecimal baselineEmissions;

    @Column(name = "target_emissions")
    private BigDecimal targetEmissions;

    @Column(name = "current_emissions")
    private BigDecimal currentEmissions = BigDecimal.ZERO;

    @Column(name = "current_reduction_percentage")
    private BigDecimal currentReductionPercentage = BigDecimal.ZERO;

    @Column(name = "duration_days")
    private Integer durationDays = 30;

    @Column(name = "prediction_status")
    private String predictionStatus = "INSUFFICIENT_DATA";

    @Column(name = "category", length = 50)
    private String category;

    @Enumerated(EnumType.STRING)
    private GoalStatus status = GoalStatus.ACTIVE;

    @Column(name = "has_activity_data")
    private Boolean hasActivityData = false;

    @Column(name = "celebration_shown")
    private Boolean celebrationShown = false;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "completion_email_status", nullable = false, length = 30)
    private String completionEmailStatus = "NONE";

    @Column(name = "completion_email_sent_at")
    private OffsetDateTime completionEmailSentAt;

    @Column(name = "completion_email_attempts", nullable = false)
    private int completionEmailAttempts = 0;

    @Column(name = "completion_email_last_error", columnDefinition = "TEXT")
    private String completionEmailLastError;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}