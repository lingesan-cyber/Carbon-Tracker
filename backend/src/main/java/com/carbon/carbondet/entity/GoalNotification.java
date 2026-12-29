package com.carbon.carbondet.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;

@Entity
@Table(name = "goal_notifications")
@Getter
@Setter
@NoArgsConstructor
public class GoalNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "goal_id")
    private Goal goal;

    @Column(name = "recipient_role", nullable = false, length = 30)
    private String recipientRole = "USER";

    @Column(name = "category", nullable = false, length = 50)
    private String category = "GENERAL";

    @Column(name = "title", length = 200)
    private String title;

    @Column(name = "notification_type", nullable = false)
    private String notificationType;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "event_key")
    private String eventKey;

    @Column(name = "reference_type", length = 60)
    private String referenceType;

    @Column(name = "reference_id")
    private Long referenceId;

    @Column(name = "action_url", length = 255)
    private String actionUrl;

    @Column(name = "translation_key", length = 120)
    private String translationKey;

    @Column(name = "translation_params", columnDefinition = "TEXT")
    private String translationParams;

    @Column(name = "is_read", nullable = false)
    private boolean isRead = false;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "read_at")
    private OffsetDateTime readAt;
}
