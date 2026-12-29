package com.carbon.carbondet;

import com.carbon.carbondet.entity.GoalNotification;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class NotificationRetentionIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private GoalNotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void cleanupExpiredNotifications_removesOnlyStrictlyOlderThanSevenDaysAcrossAllRoles() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        User user = new User();
        user.setName("Retention User");
        user.setEmail("retention-user-" + suffix + "@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123"));
        user.setRole(Role.USER);
        user.setActive(true);
        user = userRepository.save(user);

        User admin = new User();
        admin.setName("Retention Admin");
        admin.setEmail("retention-admin-" + suffix + "@example.com");
        admin.setPasswordHash(passwordEncoder.encode("Password123"));
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin = userRepository.save(admin);

        Organization org = new Organization();
        org.setOrganizationName("Retention Org " + suffix);
        org.setEmail("retention-org-" + suffix + "@example.com");
        org.setPasswordHash(passwordEncoder.encode("Password123"));
        org.setStatus(OrganizationStatus.ACTIVE);
        org.setVerificationStatus(OrganizationVerificationStatus.APPROVED);
        org = organizationRepository.save(org);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        // Today & 6 days ago (must remain)
        GoalNotification userToday = saveNotif(user, null, "USER", "Today User", false, now);
        GoalNotification userSixDays = saveNotif(user, null, "USER", "6d User", false, now.minusDays(6));
        GoalNotification adminSixDays = saveNotif(admin, null, "ADMIN", "6d Admin", false, now.minusDays(6));
        GoalNotification orgSixDays = saveNotif(null, org, "ORGANIZATION", "6d Org", false, now.minusDays(6));

        // Older than 7 days (both unread & read, all 3 roles — must be deleted)
        GoalNotification userExpiredUnread = saveNotif(user, null, "USER", "8d User Unread", false, now.minusDays(8));
        GoalNotification userExpiredRead = saveNotif(user, null, "USER", "9d User Read", true, now.minusDays(9));
        GoalNotification adminExpiredUnread = saveNotif(admin, null, "ADMIN", "8d Admin Unread", false, now.minusDays(8));
        GoalNotification adminExpiredRead = saveNotif(admin, null, "ADMIN", "10d Admin Read", true, now.minusDays(10));
        GoalNotification orgExpiredUnread = saveNotif(null, org, "ORGANIZATION", "8d Org Unread", false, now.minusDays(8));
        GoalNotification orgExpiredRead = saveNotif(null, org, "ORGANIZATION", "12d Org Read", true, now.minusDays(12));

        int deleted = notificationService.cleanupExpiredNotifications();

        assertThat(deleted).isGreaterThanOrEqualTo(6);

        // Kept notifications
        assertThat(notificationRepository.existsById(userToday.getId())).isTrue();
        assertThat(notificationRepository.existsById(userSixDays.getId())).isTrue();
        assertThat(notificationRepository.existsById(adminSixDays.getId())).isTrue();
        assertThat(notificationRepository.existsById(orgSixDays.getId())).isTrue();

        // Deleted notifications
        assertThat(notificationRepository.existsById(userExpiredUnread.getId())).isFalse();
        assertThat(notificationRepository.existsById(userExpiredRead.getId())).isFalse();
        assertThat(notificationRepository.existsById(adminExpiredUnread.getId())).isFalse();
        assertThat(notificationRepository.existsById(adminExpiredRead.getId())).isFalse();
        assertThat(notificationRepository.existsById(orgExpiredUnread.getId())).isFalse();
        assertThat(notificationRepository.existsById(orgExpiredRead.getId())).isFalse();

        // Unread counts & paginated history exclude expired records
        assertThat(notificationService.getUserUnreadCount(user.getEmail())).isEqualTo(2);
        assertThat(notificationService.getUserNotifications(user.getEmail(), false, 0, 20).totalElements()).isEqualTo(2);
        assertThat(notificationService.getAdminUnreadCount(admin.getEmail())).isEqualTo(1);
        assertThat(notificationService.getAdminNotifications(admin.getEmail(), false, 0, 20).totalElements()).isEqualTo(1);
        assertThat(notificationService.getOrganizationUnreadCount(org.getEmail())).isEqualTo(1);
        assertThat(notificationService.getOrganizationNotifications(org.getEmail(), false, 0, 20).totalElements()).isEqualTo(1);

        // Other application entities remain completely untouched
        assertThat(userRepository.existsById(user.getId())).isTrue();
        assertThat(userRepository.existsById(admin.getId())).isTrue();
        assertThat(organizationRepository.existsById(org.getId())).isTrue();
    }

    private GoalNotification saveNotif(
            User user,
            Organization org,
            String role,
            String title,
            boolean read,
            OffsetDateTime createdAt
    ) {
        GoalNotification notif = new GoalNotification();
        notif.setUser(user);
        notif.setOrganization(org);
        notif.setRecipientRole(role);
        notif.setCategory("GENERAL");
        notif.setNotificationType("RETENTION_TEST");
        notif.setTitle(title);
        notif.setMessage(title + " message");
        notif.setRead(read);
        GoalNotification saved = notificationRepository.saveAndFlush(notif);
        // Override @CreationTimestamp explicitly to test historical ages accurately
        jdbcTemplate.update(
                "UPDATE goal_notifications SET created_at = ? WHERE id = ?",
                createdAt,
                saved.getId()
        );
        return saved;
    }
}
