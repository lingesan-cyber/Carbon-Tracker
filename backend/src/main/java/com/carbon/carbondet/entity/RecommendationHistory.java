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
@Table(name = "recommendation_history")
@Getter
@Setter
@NoArgsConstructor
public class RecommendationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 10)
    private String language;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "total_emissions_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalEmissionsKg;

    @Column(name = "total_activities_logged", nullable = false)
    private Long totalActivitiesLogged;

    @Column(name = "total_potential_reduction_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalPotentialReductionKg;

    @Column(name = "total_potential_reduction_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal totalPotentialReductionPercentage;

    @Column(name = "ai_summary", columnDefinition = "TEXT")
    private String aiSummary;

    @Column(name = "recommendations_count", nullable = false)
    private Integer recommendationsCount;

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
