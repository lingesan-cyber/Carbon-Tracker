package com.carbon.carbondet.entity;

import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "organizations")
@Getter
@Setter
@NoArgsConstructor
public class Organization {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_name", nullable = false, length = 150)
    private String organizationName;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrganizationStatus status = OrganizationStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20)
    private OrganizationVerificationStatus verificationStatus = OrganizationVerificationStatus.APPROVED;

    @Column(name = "submitted_at")
    private OffsetDateTime submittedAt;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "legal_organization_name", length = 200)
    private String legalOrganizationName;

    @Column(name = "organization_type", length = 80)
    private String organizationType;

    @Column(name = "registration_number", length = 100)
    private String registrationNumber;

    @Column(name = "tax_id", length = 100)
    private String taxId;

    @Column(name = "organization_size", length = 40)
    private String organizationSize;

    @Column(name = "contact_person_name", length = 150)
    private String contactPersonName;

    @Column(name = "contact_person_designation", length = 120)
    private String contactPersonDesignation;

    @Column(name = "alternate_contact_phone", length = 40)
    private String alternateContactPhone;

    @Column(name = "country", length = 100)
    private String country;

    @Column(name = "state_province", length = 100)
    private String stateProvince;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "postal_code", length = 30)
    private String postalCode;

    @Column(name = "consent_accepted", nullable = false)
    private boolean consentAccepted = false;

    @Column(name = "consent_accepted_at")
    private OffsetDateTime consentAcceptedAt;

    @Column(name = "preferred_language", nullable = false, length = 16)
    private String preferredLanguage = "en";

    @Column(name = "contact_email", length = 255)
    private String contactEmail;

    @Column(name = "contact_phone", length = 40)
    private String contactPhone;

    @Column(name = "website", length = 255)
    private String website;

    @Column(name = "address", length = 255)
    private String address;

    @Column(name = "industry", length = 100)
    private String industry;

    @Column(name = "logo_file_name", length = 255)
    private String logoFileName;

    @Column(name = "logo_content_type", length = 100)
    private String logoContentType;

    @Column(name = "logo_size")
    private Long logoSize;

    @Column(name = "logo_updated_at")
    private OffsetDateTime logoUpdatedAt;

    @Column(name = "notify_employee_activity", nullable = false)
    private boolean notifyEmployeeActivity = true;

    @Column(name = "notify_analytics_updates", nullable = false)
    private boolean notifyAnalyticsUpdates = true;

    @Column(name = "notify_account_alerts", nullable = false)
    private boolean notifyAccountAlerts = true;

    @Column(name = "monthly_emission_target_kg", precision = 14, scale = 2)
    private BigDecimal monthlyEmissionTargetKg;

    @Column(name = "welcome_email_eligible", nullable = false)
    private boolean welcomeEmailEligible = false;

    @Column(name = "welcome_email_status", nullable = false, length = 20)
    private String welcomeEmailStatus = "NONE";

    @Column(name = "welcome_email_sent_at")
    private OffsetDateTime welcomeEmailSentAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
