package com.carbon.carbondet.entity;

import java.time.OffsetDateTime;
import java.math.BigDecimal;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.carbon.carbondet.enums.Role;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "users")
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.USER;

    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 100)
    private String city;

    @Column(length = 100)
    private String country;

    @Column(name = "preferred_transportation_mode", length = 50)
    private String preferredTransportationMode;

    @Column(name = "preferred_diet_type", length = 50)
    private String preferredDietType;

    @Column(name = "household_size")
    private Integer householdSize;

    @Column(name = "sustainability_goal", length = 255)
    private String sustainabilityGoal;

    @Column(name = "target_carbon_reduction_percentage", precision = 5, scale = 2)
    private BigDecimal targetCarbonReductionPercentage;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword = false;

    @Column(name = "preferred_language", nullable = false, length = 16)
    private String preferredLanguage = "en";

    @Column(name = "email_goal_notifications", nullable = false)
    private boolean emailGoalNotifications = true;

    @Column(name = "welcome_email_eligible", nullable = false)
    private boolean welcomeEmailEligible = false;

    @Column(name = "welcome_email_status", nullable = false, length = 20)
    private String welcomeEmailStatus = "NONE";

    @Column(name = "welcome_email_sent_at")
    private OffsetDateTime welcomeEmailSentAt;

    @Column(name = "phone", length = 40)
    private String phone;

    @Column(name = "profile_photo_file_name", length = 255)
    private String profilePhotoFileName;

    @Column(name = "profile_photo_content_type", length = 100)
    private String profilePhotoContentType;

    @Column(name = "profile_photo_updated_at")
    private OffsetDateTime profilePhotoUpdatedAt;

    @Column(name = "last_login_at")
    private OffsetDateTime lastLoginAt;

    @Column(name = "admin_email_notifications", nullable = false)
    private boolean adminEmailNotifications = true;

    @Column(name = "admin_in_app_notifications", nullable = false)
    private boolean adminInAppNotifications = true;

    @Column(name = "admin_org_verification_notifications", nullable = false)
    private boolean adminOrgVerificationNotifications = true;

    @Column(name = "admin_support_ticket_notifications", nullable = false)
    private boolean adminSupportTicketNotifications = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public String getPreferredTransportationMode() {
        return preferredTransportationMode;
    }

    public void setPreferredTransportationMode(String preferredTransportationMode) {
        this.preferredTransportationMode = preferredTransportationMode;
    }

    public String getPreferredDietType() {
        return preferredDietType;
    }

    public void setPreferredDietType(String preferredDietType) {
        this.preferredDietType = preferredDietType;
    }

    public Integer getHouseholdSize() {
        return householdSize;
    }

    public void setHouseholdSize(Integer householdSize) {
        this.householdSize = householdSize;
    }

    public String getSustainabilityGoal() {
        return sustainabilityGoal;
    }

    public void setSustainabilityGoal(String sustainabilityGoal) {
        this.sustainabilityGoal = sustainabilityGoal;
    }

    public BigDecimal getTargetCarbonReductionPercentage() {
        return targetCarbonReductionPercentage;
    }

    public void setTargetCarbonReductionPercentage(BigDecimal targetCarbonReductionPercentage) {
        this.targetCarbonReductionPercentage = targetCarbonReductionPercentage;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    public String getPreferredLanguage() {
        return preferredLanguage;
    }

    public void setPreferredLanguage(String preferredLanguage) {
        this.preferredLanguage = preferredLanguage;
    }

    public boolean isEmailGoalNotifications() {
        return emailGoalNotifications;
    }

    public void setEmailGoalNotifications(boolean emailGoalNotifications) {
        this.emailGoalNotifications = emailGoalNotifications;
    }

    public boolean isWelcomeEmailEligible() {
        return welcomeEmailEligible;
    }

    public void setWelcomeEmailEligible(boolean welcomeEmailEligible) {
        this.welcomeEmailEligible = welcomeEmailEligible;
    }

    public String getWelcomeEmailStatus() {
        return welcomeEmailStatus;
    }

    public void setWelcomeEmailStatus(String welcomeEmailStatus) {
        this.welcomeEmailStatus = welcomeEmailStatus;
    }

    public OffsetDateTime getWelcomeEmailSentAt() {
        return welcomeEmailSentAt;
    }

    public void setWelcomeEmailSentAt(OffsetDateTime welcomeEmailSentAt) {
        this.welcomeEmailSentAt = welcomeEmailSentAt;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getProfilePhotoFileName() {
        return profilePhotoFileName;
    }

    public void setProfilePhotoFileName(String profilePhotoFileName) {
        this.profilePhotoFileName = profilePhotoFileName;
    }

    public String getProfilePhotoContentType() {
        return profilePhotoContentType;
    }

    public void setProfilePhotoContentType(String profilePhotoContentType) {
        this.profilePhotoContentType = profilePhotoContentType;
    }

    public OffsetDateTime getProfilePhotoUpdatedAt() {
        return profilePhotoUpdatedAt;
    }

    public void setProfilePhotoUpdatedAt(OffsetDateTime profilePhotoUpdatedAt) {
        this.profilePhotoUpdatedAt = profilePhotoUpdatedAt;
    }

    public OffsetDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(OffsetDateTime lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public boolean isAdminEmailNotifications() {
        return adminEmailNotifications;
    }

    public void setAdminEmailNotifications(boolean adminEmailNotifications) {
        this.adminEmailNotifications = adminEmailNotifications;
    }

    public boolean isAdminInAppNotifications() {
        return adminInAppNotifications;
    }

    public void setAdminInAppNotifications(boolean adminInAppNotifications) {
        this.adminInAppNotifications = adminInAppNotifications;
    }

    public boolean isAdminOrgVerificationNotifications() {
        return adminOrgVerificationNotifications;
    }

    public void setAdminOrgVerificationNotifications(boolean adminOrgVerificationNotifications) {
        this.adminOrgVerificationNotifications = adminOrgVerificationNotifications;
    }

    public boolean isAdminSupportTicketNotifications() {
        return adminSupportTicketNotifications;
    }

    public void setAdminSupportTicketNotifications(boolean adminSupportTicketNotifications) {
        this.adminSupportTicketNotifications = adminSupportTicketNotifications;
    }
}