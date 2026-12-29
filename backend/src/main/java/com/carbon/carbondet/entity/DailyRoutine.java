package com.carbon.carbondet.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;

@Entity
@Table(name = "daily_routines")
@Getter
@Setter
@NoArgsConstructor
public class DailyRoutine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "routine_name", nullable = false, length = 120)
    private String routineName;

    @Column(nullable = false, length = 50)
    private String category;

    @Column(name = "activity_type", nullable = false, length = 80)
    private String activityType;

    @Column(nullable = false, precision = 12, scale = 4)
    private BigDecimal quantity;

    @Column(nullable = false, length = 40)
    private String unit;

    @Column(name = "repeat_frequency", nullable = false, length = 20)
    private String repeatFrequency = "WEEKLY";

    @Column(name = "days_of_week", nullable = false, length = 80)
    private String daysOfWeek;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "logging_time")
    private LocalTime loggingTime;

    @Column(name = "auto_log_enabled", nullable = false)
    private boolean autoLogEnabled = true;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "last_generated_date")
    private LocalDate lastGeneratedDate;

    @Column(name = "end_warning_notified", nullable = false)
    private boolean endWarningNotified = false;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
